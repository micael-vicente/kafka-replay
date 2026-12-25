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

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;

/**
 * Boots the application with its default configuration against an in-process broker and drives the example fixture.
 */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.NONE,
    properties = "mock.kafka.bootstrap-servers=${spring.embedded.kafka.brokers}")
@EmbeddedKafka(partitions = 1)
class EndToEndTest {

    @Autowired
    private EmbeddedKafkaBroker broker;

    @Autowired
    private KafkaListenerEndpointRegistry listeners;

    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;

    @Test
    void publishesTheMockResponseForAMatchingMessage() {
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
        }
    }
}
