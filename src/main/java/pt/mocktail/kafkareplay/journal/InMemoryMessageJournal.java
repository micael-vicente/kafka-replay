package pt.mocktail.kafkareplay.journal;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

/**
 * Keeps the most recent entries in memory. They are lost on restart.
 */
@Component
@EnableConfigurationProperties(JournalProperties.class)
public class InMemoryMessageJournal implements MessageJournal {

    private final Deque<JournalEntry> entries = new ArrayDeque<>();
    private final int size;

    public InMemoryMessageJournal(JournalProperties properties) {
        this.size = properties.size();
    }

    @Override
    public synchronized void record(JournalEntry entry) {
        entries.addFirst(entry);
        while (entries.size() > size) {
            entries.removeLast();
        }
    }

    @Override
    public synchronized List<JournalEntry> find(JournalQuery query) {
        return entries.stream().filter(query::matches).toList();
    }

    @Override
    public synchronized void clear() {
        entries.clear();
    }
}
