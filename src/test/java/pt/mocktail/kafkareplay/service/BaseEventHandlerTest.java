package pt.mocktail.kafkareplay.service;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import pt.mocktail.kafkareplay.persistence.NoDBFixtureRepo;
import pt.mocktail.kafkareplay.service.template.ResponseRenderer;
import pt.mocktail.kafkareplay.service.json.condition.EqualsMatcher;
import java.util.Set;
import static org.mockito.ArgumentMatchers.argThat;
import org.junit.jupiter.api.Test;
import pt.mocktail.kafkareplay.journal.FixtureResult;
import pt.mocktail.kafkareplay.journal.InMemoryMessageJournal;
import pt.mocktail.kafkareplay.journal.JournalProperties;
import pt.mocktail.kafkareplay.journal.JournalQuery;
import pt.mocktail.kafkareplay.journal.Outcome;
import static org.junit.jupiter.api.Assertions.assertEquals;
import pt.mocktail.kafkareplay.persistence.FixtureRepository;
import pt.mocktail.kafkareplay.service.json.BaseEventHandler;
import pt.mocktail.kafkareplay.service.json.condition.MatcherStrategy;

import java.util.List;

import static org.mockito.Mockito.*;

class BaseEventHandlerTest {

    private final FixtureRepository mockRepository = mock(FixtureRepository.class);
    private final MockerProducer mockerProducer = mock(MockerProducer.class);
    private final ResponseRenderer mockRenderer = mock(ResponseRenderer.class);
    private final MatcherStrategy mockConditionStrategy = mock(MatcherStrategy.class);

    private final InMemoryMessageJournal journal = new InMemoryMessageJournal(new JournalProperties(10));

    @Test
    void testWhenEventMissingOriginThenFindNoConditionsAndDoNothing() {
        BaseEventHandler handler = new BaseEventHandler(mockerProducer, mockRepository, mockRenderer, mockConditionStrategy, journal);

        Event event = Event.builder()
            .message("envelop")
            .build();

        handler.handleEvent(event);

        verify(mockRepository, times(1)).getAllByOrigin(null);
        verifyNoInteractions(mockerProducer, mockRenderer);
    }

    @Test
    void testWhenNoConditionsFoundForOriginThenDoNothing() {
        BaseEventHandler handler = new BaseEventHandler(mockerProducer, mockRepository, mockRenderer, mockConditionStrategy, journal);

        Event event = Event.builder()
            .origin("not_found")
            .message("envelop")
            .build();

        when(mockRepository.getAllByOrigin("not_found")).thenReturn(List.of());

        handler.handleEvent(event);

        verify(mockRepository, times(1)).getAllByOrigin("not_found");
        verifyNoInteractions(mockerProducer, mockRenderer);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "{\"eventType\":\"REQUEST_UPDATE\",\"entityData\":\"{\\\"id\\\":\\\"7\\\"}\"}",
        "{\"eventType\":\"REQUEST_UPDATE\",\"entityData\":{\"id\":\"7\"}}"
    })
    void testUnwrapsStringAndObjectEnvelopes(String message) {
        BaseEventHandler handler = new BaseEventHandler(mockerProducer, new NoDBFixtureRepo(),
            new ResponseRenderer(),
            new MatcherStrategy(Set.of(new EqualsMatcher())), journal);

        handler.handleEvent(Event.builder().origin("topic-d").message(message).build());

        verify(mockerProducer).send(argThat(sent -> sent.destination().equals("destination-topic-d")
            && sent.value().contains("\\\"field1\\\":\\\"7\\\"")));
    }

    @Test
    void testSkipsFixtureWhenEnvelopeFieldIsMissing() {
        BaseEventHandler handler = new BaseEventHandler(mockerProducer, new NoDBFixtureRepo(), mockRenderer, mockConditionStrategy, journal);

        handler.handleEvent(Event.builder().origin("topic-d").message("{\"eventType\":\"REQUEST_UPDATE\"}").build());

        verifyNoInteractions(mockerProducer);
    }

    @Test
    void testRecordsWhyAFixtureDidNotMatch() {
        BaseEventHandler handler = new BaseEventHandler(mockerProducer, new NoDBFixtureRepo(), mockRenderer,
            new MatcherStrategy(Set.of(new EqualsMatcher())), journal);

        handler.handleEvent(Event.builder().origin("topic-d").message("{\"eventType\":\"OTHER\",\"entityData\":{}}").build());

        FixtureResult result = journal.find(new JournalQuery(null, null, null, null)).get(0).fixtures().get(0);
        assertEquals(Outcome.NOT_MATCHED, result.outcome());
        assertEquals("envelope $.eventType expected EQUAL 'REQUEST_UPDATE', but it was 'OTHER'", result.reason());
    }

    @Test
    void testRecordsAFailureInsteadOfThrowing() {
        BaseEventHandler handler = new BaseEventHandler(mockerProducer, new NoDBFixtureRepo(), new ResponseRenderer(),
            new MatcherStrategy(Set.of(new EqualsMatcher())), journal);

        handler.handleEvent(Event.builder().origin("topic-d").message("{\"eventType\":\"REQUEST_UPDATE\",\"entityData\":{}}").build());

        FixtureResult result = journal.find(new JournalQuery(null, null, null, null)).get(0).fixtures().get(0);
        assertEquals(Outcome.FAILED, result.outcome());
        verifyNoInteractions(mockerProducer);
    }

}
