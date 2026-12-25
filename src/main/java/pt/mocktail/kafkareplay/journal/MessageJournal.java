package pt.mocktail.kafkareplay.journal;

import java.util.List;

public interface MessageJournal {

    void record(JournalEntry entry);

    /**
     * @return the matching entries, newest first
     */
    List<JournalEntry> find(JournalQuery query);

    void clear();
}
