package pt.mocktail.kafkareplay.journal;

import pt.mocktail.kafkareplay.service.MessageHeader;

import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * A header with its value read as UTF-8 text, which is how the journal shows it.
 */
public record Header(String name, String value) {

    public static List<Header> from(List<MessageHeader> headers) {
        return headers.stream()
            .map(h -> new Header(h.name(), h.value() == null ? null : new String(h.value(), StandardCharsets.UTF_8)))
            .toList();
    }
}
