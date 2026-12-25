package pt.mocktail.kafkareplay.journal;

import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * @param size how many messages the journal keeps
 */
@Validated
@ConfigurationProperties(prefix = "mock.journal")
public record JournalProperties(@Positive @DefaultValue("500") int size) {
}
