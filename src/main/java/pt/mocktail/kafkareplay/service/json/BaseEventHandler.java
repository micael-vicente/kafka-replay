package pt.mocktail.kafkareplay.service.json;

import com.jayway.jsonpath.JsonPath;
import com.jayway.jsonpath.PathNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import pt.mocktail.kafkareplay.journal.FixtureResult;
import pt.mocktail.kafkareplay.journal.Header;
import pt.mocktail.kafkareplay.journal.JournalEntry;
import pt.mocktail.kafkareplay.journal.MessageJournal;
import pt.mocktail.kafkareplay.persistence.Condition;
import pt.mocktail.kafkareplay.persistence.Fixture;
import pt.mocktail.kafkareplay.persistence.FixtureRepository;
import pt.mocktail.kafkareplay.service.Event;
import pt.mocktail.kafkareplay.service.EventHandler;
import pt.mocktail.kafkareplay.service.MessageHeader;
import pt.mocktail.kafkareplay.service.OutgoingMessage;
import pt.mocktail.kafkareplay.service.MockerProducer;
import pt.mocktail.kafkareplay.service.json.condition.MatcherStrategy;
import pt.mocktail.kafkareplay.service.template.ResponseRenderer;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class BaseEventHandler implements EventHandler {
    private final MockerProducer producer;
    private final FixtureRepository repo;
    private final ResponseRenderer renderer;
    private final MatcherStrategy conditionMatcher;
    private final MessageJournal journal;

    @Override
    public String getQualifier() {
        return "BASE_HANDLER";
    }

    @Override
    public void handleEvent(Event event) {
        Instant receivedAt = Instant.now();
        List<FixtureResult> results = repo.getAllByOrigin(event.getOrigin()).stream()
            .map(fixture -> handleFixture(fixture, event))
            .toList();

        journal.record(new JournalEntry(receivedAt, event.getOrigin(), event.getPartition(), event.getOffset(),
            event.getKey(), Header.from(event.getHeaders()), event.getMessage(), results));
    }

    private FixtureResult handleFixture(Fixture fixture, Event event) {
        OutgoingMessage response;
        try {
            String message = getMessage(fixture, event);

            Optional<Condition> unmet = firstUnmetCondition(fixture, event.getMessage(), message);
            if (unmet.isPresent()) {
                String reason = describe(unmet.get(), event.getMessage(), message);
                log.info("Fixture {} not matched: {}", fixture.getName(), reason);
                return FixtureResult.notMatched(fixture.getName(), reason);
            }
            response = buildResponse(fixture, message, event);
        } catch (RuntimeException e) {
            // not rethrown: a redelivery would fail the same way and repeat the other fixtures' responses
            log.error("Fixture {} failed: {}", fixture.getName(), e.getMessage());
            return FixtureResult.failed(fixture.getName(), e.getMessage());
        }

        log.info("Fixture {} matched, responding to: {}", fixture.getName(), response.destination());
        producer.send(response);
        return FixtureResult.matched(fixture.getName(), new FixtureResult.Response(
            response.destination(), response.key(), response.value(), Header.from(response.headers())));
    }

    /**
     * Envelope conditions are checked first, against the message as received, then the others against the inner one.
     */
    private Optional<Condition> firstUnmetCondition(Fixture fixture, String envelope, String message) {
        if (CollectionUtils.isEmpty(fixture.getConditions())) {
            return Optional.empty();
        }
        return fixture.getConditions().stream()
            .sorted(Comparator.comparing((Condition c) -> !Boolean.TRUE.equals(c.getOnEnvelope())))
            .filter(c -> !conditionMatcher.meetsCondition(c, Boolean.TRUE.equals(c.getOnEnvelope()) ? envelope : message))
            .findFirst();
    }

    private String describe(Condition condition, String envelope, String message) {
        boolean onEnvelope = Boolean.TRUE.equals(condition.getOnEnvelope());
        String actual;
        try {
            actual = "'" + JsonPath.parse(onEnvelope ? envelope : message).read(condition.getJsonPath()) + "'";
        } catch (PathNotFoundException e) {
            actual = "missing";
        }
        Object expected = condition.getValues() != null ? condition.getValues() : "'" + condition.getValue() + "'";
        return "%s %s%s %s, but it was %s".formatted(
            onEnvelope ? "envelope" : "message", condition.getJsonPath(), " expected " + condition.getType(), expected, actual);
    }

    private OutgoingMessage buildResponse(Fixture fixture, String message, Event event) {
        // templates read the last value of a repeated header, as Kafka's lastHeader does
        Map<String, String> requestHeaders = new HashMap<>();
        event.getHeaders().stream()
            .filter(header -> header.value() != null)
            .forEach(header -> requestHeaders.put(header.name(), new String(header.value(), StandardCharsets.UTF_8)));

        ResponseRenderer.Session session =
            renderer.newSession(message, event.getMessage(), event.getKey(), requestHeaders);
        String value = session.body(fixture.getResponse());
        String key = fixture.getKey() == null ? null : session.text(fixture.getKey());

        Map<String, String> templates = fixture.getHeaders() == null ? Map.of() : fixture.getHeaders();
        List<MessageHeader> headers = new ArrayList<>();
        if (fixture.getCopyHeaders() != null) {
            event.getHeaders().stream()
                .filter(h -> fixture.getCopyHeaders().contains(h.name()) && !templates.containsKey(h.name()))
                .forEach(headers::add);
        }
        templates.forEach((name, template) ->
            headers.add(new MessageHeader(name, session.text(template).getBytes(StandardCharsets.UTF_8))));

        return new OutgoingMessage(fixture.getDestination(), key == null || key.isEmpty() ? null : key, value, headers);
    }

    private String getMessage(Fixture fixture, Event event) {
        if (fixture.getEnvelopeField() == null) {
            return event.getMessage();
        }
        Object inner = JsonPath.parse(event.getMessage()).read(fixture.getEnvelopeField());
        // the inner message may be an escaped string or a nested object
        return inner instanceof String text ? text : JsonPath.parse(inner).jsonString();
    }
}
