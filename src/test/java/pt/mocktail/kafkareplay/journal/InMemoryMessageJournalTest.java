package pt.mocktail.kafkareplay.journal;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

class InMemoryMessageJournalTest {

    private final JournalQuery all = new JournalQuery(null, null, null, null);

    private JournalEntry entry(long offset) {
        return new JournalEntry(Instant.now(), "topic", 0, offset, null, List.of(), "{}", List.of());
    }

    @Test
    void keepsOnlyTheNewestEntriesNewestFirst() {
        InMemoryMessageJournal journal = new InMemoryMessageJournal(new JournalProperties(2));

        journal.record(entry(1));
        journal.record(entry(2));
        journal.record(entry(3));

        Assertions.assertEquals(List.of(3L, 2L), journal.find(all).stream().map(JournalEntry::offset).toList());
    }
}
