package pt.mocktail.kafkareplay.service;

import lombok.Builder;
import lombok.Data;

import java.util.List;

@Builder
@Data
public class Event {
    private String origin;
    private String message;
    private String key;
    @Builder.Default
    private List<MessageHeader> headers = List.of();
}
