package pt.mocktail.kafkareplay.journal;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.validation.autoconfigure.ValidationAutoConfiguration;
import org.springframework.context.annotation.Configuration;

class JournalPropertiesTest {

    @Configuration
    @EnableConfigurationProperties(JournalProperties.class)
    static class Config {
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1})
    void refusesToStartWithASizeThatIsNotPositive(int size) {
        new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ValidationAutoConfiguration.class))
            .withUserConfiguration(Config.class)
            .withPropertyValues("mock.journal.size=" + size)
            .run(context -> Assertions.assertNotNull(context.getStartupFailure()));
    }
}
