package pt.mocktail.kafkareplay.messaging;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import pt.mocktail.kafkareplay.service.MockerProducer;
import pt.mocktail.kafkareplay.service.OutgoingMessage;

@Slf4j
@Component
@RequiredArgsConstructor
public class MockerKafkaProducer implements MockerProducer {

    private final KafkaTemplate<String, String> kafkaTemplate;

    public void send(OutgoingMessage message) {
        ProducerRecord<String, String> record =
            new ProducerRecord<>(message.destination(), message.key(), message.value());
        message.headers().forEach(header -> record.headers().add(header.name(), header.value()));

        kafkaTemplate.send(record).whenComplete((result, error) -> {
            if (error != null) {
                log.error("Failed to publish mock response to topic: {}", message.destination(), error);
            }
        });
    }
}
