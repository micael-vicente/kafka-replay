package pt.mocktail.kafkareplay.service;

import java.util.List;

/**
 * A mock message to publish. The key is null when the message has none.
 */
public record OutgoingMessage(String destination, String key, String value, List<MessageHeader> headers) {
}
