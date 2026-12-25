package pt.mocktail.kafkareplay.service.json;

import com.jayway.jsonpath.JsonPath;
import com.jayway.jsonpath.PathNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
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
import pt.mocktail.kafkareplay.service.template.TemplateException;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class BaseEventHandler implements EventHandler {
    private final MockerProducer producer;
    private final FixtureRepository repo;
    private final ResponseRenderer renderer;
    private final MatcherStrategy conditionMatcher;

    @Override
    public String getQualifier() {
        return "BASE_HANDLER";
    }

    @Override
    public void handleEvent(Event event) {
        Collection<Fixture> fixtures = repo.getAllByOrigin(event.getOrigin());
        fixtures.forEach(f -> handleFixture(f, event));
    }

    private void handleFixture(Fixture fixture, Event event) {

        String message;
        try {
            message = getMessage(fixture, event);
        } catch (PathNotFoundException e) {
            log.info("Envelope field {} not found in message from origin: {}", fixture.getEnvelopeField(), fixture.getOrigin());
            return;
        }
        boolean proceed = true;

        if (!CollectionUtils.isEmpty(fixture.getConditions())) {
            Collection<Condition> envelopConditions = fixture.getConditions().stream()
                .filter(c -> Boolean.TRUE.equals(c.getOnEnvelope()))
                .collect(Collectors.toSet());

            proceed = envelopConditions.stream()
                .allMatch(condition -> conditionIsMet(condition, event.getMessage()));

            if (!proceed) {
                log.info("Envelop conditions not met for message from origin: {}", fixture.getOrigin());
                return;
            }

            log.info("Envelop conditions met for message from origin: {}", fixture.getOrigin());
            Collection<Condition> innerMessageConditions = fixture.getConditions().stream()
                .filter(c -> !Boolean.TRUE.equals(c.getOnEnvelope()))
                .collect(Collectors.toSet());

            proceed = innerMessageConditions.stream()
                .allMatch(condition -> conditionIsMet(condition, message));
        }

        if (proceed) {
            log.info("Sub conditions met for message from origin: {}", fixture.getOrigin());
            try {
                producer.send(buildResponse(fixture, message, event));
            } catch (TemplateException e) {
                // not rethrown: a redelivery would fail the same way and repeat the other fixtures' responses
                log.error("No response sent to: {}. {}", fixture.getDestination(), e.getMessage());
            }
        } else {
            log.info("Sub conditions not met for message from origin: {}", fixture.getOrigin());
        }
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

    private boolean conditionIsMet(Condition condition, String json) {
        return conditionMatcher.meetsCondition(condition, json);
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
