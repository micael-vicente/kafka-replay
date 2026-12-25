package pt.mocktail.kafkareplay;

import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.header.Header;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.test.EmbeddedKafkaBroker;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.kafka.test.utils.ContainerTestUtils;
import org.springframework.kafka.test.utils.KafkaTestUtils;

import org.springframework.boot.test.web.server.LocalServerPort;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;

/**
 * Boots the application with its default configuration against an in-process broker and drives the example fixture.
 */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = "mock.kafka.bootstrap-servers=${spring.embedded.kafka.brokers}")
@EmbeddedKafka(partitions = 1)
class EndToEndTest {

    @Autowired
    private EmbeddedKafkaBroker broker;

    @Autowired
    private KafkaListenerEndpointRegistry listeners;

    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;

    @LocalServerPort
    private int port;

    private final HttpClient http = HttpClient.newHttpClient();
    private final ObjectMapper json = new ObjectMapper();

    private JsonNode call(String method, String path) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
            .method(method, HttpRequest.BodyPublishers.noBody())
            .build();
        var response = http.send(request, HttpResponse.BodyHandlers.ofString());
        Assertions.assertTrue(response.statusCode() < 300, response.statusCode() + " " + response.body());
        return response.body().isEmpty() ? null : json.readTree(response.body());
    }

    private int status(String path) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path)).build();
        return http.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
    }

    /**
     * The journal is written after the response is sent, so it can trail the response briefly.
     */
    private JsonNode journal(String query, int expected) throws Exception {
        JsonNode entries = call("GET", "/journal" + query);
        for (int i = 0; i < 50 && entries.size() < expected; i++) {
            Thread.sleep(100);
            entries = call("GET", "/journal" + query);
        }
        Assertions.assertEquals(expected, entries.size(), entries.toString());
        return entries;
    }

    @Test
    void publishesTheMockResponseForAMatchingMessage() throws Exception {
        listeners.getListenerContainers().forEach(container -> ContainerTestUtils.waitForAssignment(container, 1));

        var properties = KafkaTestUtils.consumerProps(broker, "end-to-end-test", true);
        try (Consumer<String, String> consumer = new DefaultKafkaConsumerFactory<>(
            properties, new StringDeserializer(), new StringDeserializer()).createConsumer()) {
            consumer.subscribe(java.util.List.of("greeting.responses"));

            kafkaTemplate.send("greeting.requests", "{\"request\": \"greet\"}");

            var response = KafkaTestUtils.getSingleRecord(consumer, "greeting.responses");
            Assertions.assertEquals("{\"greeting\": \"Hello world!\"}", response.value());

            // a template kept in its own file, using values from the message
            kafkaTemplate.send("greeting.requests", "{\"request\": \"greet-by-name\", \"name\": \"Ana \\\"AJ\\\"\"}");

            var byName = KafkaTestUtils.getSingleRecord(consumer, "greeting.responses");
            Assertions.assertEquals(
                "{\"greeting\": \"Hello Ana \\\"AJ\\\"\", \"entityData\": \"{\\\"name\\\":\\\"Ana \\\\\\\"AJ\\\\\\\"\\\"}\"}",
                byName.value());

            // the key and headers, copied from the request or built by templates
            var request = new ProducerRecord<>("greeting.requests", "customer-7", "{\"request\": \"greet-with-key\"}");
            request.headers()
                .add("correlationId", "abc".getBytes(StandardCharsets.UTF_8))
                .add("request-id", "\"42\"".getBytes(StandardCharsets.UTF_8))
                .add("not-copied", "x".getBytes(StandardCharsets.UTF_8));
            kafkaTemplate.send(request);

            var withKey = KafkaTestUtils.getSingleRecord(consumer, "greeting.responses");
            Assertions.assertEquals("customer-7", withKey.key());
            Assertions.assertEquals(
                Map.of("correlationId", "abc", "in-reply-to", "\"42\"", "mocked-by", "kafka-replay"),
                StreamSupport.stream(withKey.headers().spliterator(), false)
                    .collect(Collectors.toMap(Header::key, h -> new String(h.value(), StandardCharsets.UTF_8))));

            // the API shows what was loaded and what happened to each message
            Assertions.assertEquals(3, call("GET", "/fixtures").size());
            // newest first
            Assertions.assertTrue(journal("", 3).get(0).get("message").asString().contains("greet-with-key"));

            var byHeader = journal("?header=correlationId:abc", 1).get(0);
            Assertions.assertEquals("customer-7", byHeader.get("key").asString());
            Assertions.assertEquals(1, journal("?key=customer-7&topic=greeting.requests", 1).size());
            journal("?topic=other", 0);
            journal("?since=2999-01-01T00:00:00Z", 0);

            var results = byHeader.get("fixtures");
            Assertions.assertEquals(3, results.size());
            for (JsonNode result : results) {
                if (result.get("fixture").asString().equals("greet-with-key-fixture.json")) {
                    Assertions.assertEquals("MATCHED", result.get("outcome").asString());
                    Assertions.assertEquals("customer-7", result.get("response").get("key").asString());
                } else {
                    Assertions.assertEquals("NOT_MATCHED", result.get("outcome").asString());
                    Assertions.assertTrue(result.get("reason").asString().contains("$.request"), result.toString());
                }
            }

            Assertions.assertEquals(400, status("/journal?header=no-separator"));
            Assertions.assertEquals(400, status("/journal?since=yesterday"));

            call("DELETE", "/journal");
            journal("", 0);
        }
    }
}
