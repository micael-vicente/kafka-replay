package pt.mocktail.kafkareplay.service;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import pt.mocktail.kafkareplay.persistence.NoDBFixtureRepo;
import pt.mocktail.kafkareplay.service.json.condition.EqualsMatcher;
import pt.mocktail.kafkareplay.service.json.mapping.JsonPathMapper;
import pt.mocktail.kafkareplay.service.json.mapping.UUIDMapper;
import java.util.Set;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import org.junit.jupiter.api.Test;
import pt.mocktail.kafkareplay.persistence.FixtureRepository;
import pt.mocktail.kafkareplay.service.json.BaseEventHandler;
import pt.mocktail.kafkareplay.service.json.condition.MatcherStrategy;
import pt.mocktail.kafkareplay.service.json.mapping.MappingStrategy;

import java.util.List;

import static org.mockito.Mockito.*;

class BaseEventHandlerTest {

    private final FixtureRepository mockRepository = mock(FixtureRepository.class);
    private final MockerProducer mockerProducer = mock(MockerProducer.class);
    private final MappingStrategy mockMappingStrategy = mock(MappingStrategy.class);
    private final MatcherStrategy mockConditionStrategy = mock(MatcherStrategy.class);

    @Test
    void testWhenEventMissingOriginThenFindNoConditionsAndDoNothing() {
        BaseEventHandler handler = new BaseEventHandler(mockerProducer, mockRepository, mockMappingStrategy, mockConditionStrategy);

        Event event = Event.builder()
            .message("envelop")
            .build();

        handler.handleEvent(event);

        verify(mockRepository, times(1)).getAllByOrigin(null);
        verifyNoInteractions(mockerProducer, mockMappingStrategy);
    }

    @Test
    void testWhenNoConditionsFoundForOriginThenDoNothing() {
        BaseEventHandler handler = new BaseEventHandler(mockerProducer, mockRepository, mockMappingStrategy, mockConditionStrategy);

        Event event = Event.builder()
            .origin("not_found")
            .message("envelop")
            .build();

        when(mockRepository.getAllByOrigin("not_found")).thenReturn(List.of());

        handler.handleEvent(event);

        verify(mockRepository, times(1)).getAllByOrigin("not_found");
        verifyNoInteractions(mockerProducer, mockMappingStrategy);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "{\"eventType\":\"REQUEST_UPDATE\",\"entityData\":\"{\\\"id\\\":\\\"7\\\"}\"}",
        "{\"eventType\":\"REQUEST_UPDATE\",\"entityData\":{\"id\":\"7\"}}"
    })
    void testUnwrapsStringAndObjectEnvelopes(String message) {
        BaseEventHandler handler = new BaseEventHandler(mockerProducer, new NoDBFixtureRepo(),
            new MappingStrategy(Set.of(new JsonPathMapper(), new UUIDMapper())),
            new MatcherStrategy(Set.of(new EqualsMatcher())));

        handler.handleEvent(Event.builder().origin("topic-d").message(message).build());

        verify(mockerProducer).sendMessage(eq("destination-topic-d"), contains("\\\"field1\\\":\\\"7\\\""));
    }

    @Test
    void testSkipsFixtureWhenEnvelopeFieldIsMissing() {
        BaseEventHandler handler = new BaseEventHandler(mockerProducer, new NoDBFixtureRepo(), mockMappingStrategy, mockConditionStrategy);

        handler.handleEvent(Event.builder().origin("topic-d").message("{\"eventType\":\"REQUEST_UPDATE\"}").build());

        verifyNoInteractions(mockerProducer);
    }

}
