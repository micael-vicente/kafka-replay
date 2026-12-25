package pt.mocktail.kafkareplay.journal;

import java.time.Instant;

/**
 * Filters on the journal. A null filter matches everything.
 */
public record JournalQuery(String topic, String key, Header header, Instant since) {

    public boolean matches(JournalEntry entry) {
        return (topic == null || topic.equals(entry.topic()))
            && (key == null || key.equals(entry.key()))
            && (header == null || entry.headers().contains(header))
            && (since == null || !entry.receivedAt().isBefore(since));
    }
}
