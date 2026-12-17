package pt.mocktail.kafkareplay.messaging;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import pt.mocktail.kafkareplay.service.MockerProducer;

@Slf4j
@Component
@RequiredArgsConstructor
public class MockerKafkaProducer implements MockerProducer {

    private final KafkaTemplate<String, String> kafkaTemplate;

    public void sendMessage(String topicName, String msg) {
        kafkaTemplate.send(topicName, msg).whenComplete((result, error) -> {
            if (error != null) {
                log.error("Failed to publish mock response to topic: {}", topicName, error);
            }
        });
    }
}
