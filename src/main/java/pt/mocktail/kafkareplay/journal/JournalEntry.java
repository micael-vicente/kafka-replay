package pt.mocktail.kafkareplay.journal;

import java.time.Instant;
import java.util.List;

/**
 * A received message and what was done with it.
 */
public record JournalEntry(
    Instant receivedAt,
    String topic,
    int partition,
    long offset,
    String key,
    List<Header> headers,
    String message,
    List<FixtureResult> fixtures) {
}
