package pt.mocktail.kafkareplay.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import pt.mocktail.kafkareplay.persistence.FixtureRepository;

@Configuration
public class MockTopicsConfig {

    /**
     * The mock listens on exactly the topics its fixtures use as origin.
     */
    @Bean
    String[] mockTopics(FixtureRepository repository) {
        String[] topics = repository.getOrigins().toArray(String[]::new);
        if (topics.length == 0) {
            throw new IllegalStateException("No fixtures found, so there is no topic to listen on");
        }
        return topics;
    }
}
