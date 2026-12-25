package pt.mocktail.kafkareplay.service;

/**
 * A message header. A name can appear more than once in a message.
 */
public record MessageHeader(String name, byte[] value) {
}
