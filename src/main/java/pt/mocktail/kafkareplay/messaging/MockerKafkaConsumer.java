package pt.mocktail.kafkareplay.messaging;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;
import pt.mocktail.kafkareplay.service.Event;
import pt.mocktail.kafkareplay.service.EventRouter;
import pt.mocktail.kafkareplay.service.MessageHeader;
import pt.mocktail.kafkareplay.service.exception.HandlerNotFoundException;

import java.util.Arrays;

@Slf4j
@Service
@RequiredArgsConstructor
public class MockerKafkaConsumer {

    private final EventRouter eventRouter;

    @KafkaListener(topics = "#{@mockTopics}", groupId = "${mock.kafka.consumer-group}", concurrency = "3")
    public void readAny(ConsumerRecord<String, String> record) {
        String topic = record.topic();
        log.info("Received message from topic: {}", topic);

        Event event = Event.builder()
            .origin(topic)
            .partition(record.partition())
            .offset(record.offset())
            .message(record.value())
            .key(record.key())
            .headers(Arrays.stream(record.headers().toArray())
                .map(header -> new MessageHeader(header.key(), header.value()))
                .toList())
            .build();

        try {
            eventRouter.route("BASE_HANDLER", event);
        } catch (HandlerNotFoundException e) {
            log.warn("No Handler found for event coming from topic: {}", topic);
        }

        log.info("Message from topic: {} has been handled", topic);
    }
}
