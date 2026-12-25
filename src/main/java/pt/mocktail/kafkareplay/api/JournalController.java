package pt.mocktail.kafkareplay.api;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import pt.mocktail.kafkareplay.journal.Header;
import pt.mocktail.kafkareplay.journal.JournalEntry;
import pt.mocktail.kafkareplay.journal.JournalQuery;
import pt.mocktail.kafkareplay.journal.MessageJournal;

import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/journal")
@RequiredArgsConstructor
public class JournalController {

    private final MessageJournal journal;

    /**
     * @param header as name:value
     * @param since  an ISO-8601 instant, such as 2026-01-31T10:15:00Z
     */
    @GetMapping
    public List<JournalEntry> find(@RequestParam(required = false) String topic,
                                   @RequestParam(required = false) String key,
                                   @RequestParam(required = false) Header header,
                                   @RequestParam(required = false) Instant since) {
        return journal.find(new JournalQuery(topic, key, header, since));
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void clear() {
        journal.clear();
    }
}
