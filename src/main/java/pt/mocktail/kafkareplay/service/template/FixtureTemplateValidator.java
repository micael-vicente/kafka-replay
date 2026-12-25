package pt.mocktail.kafkareplay.service.template;

import org.springframework.stereotype.Component;
import pt.mocktail.kafkareplay.persistence.FixtureRepository;

/**
 * Compiles every fixture's template at startup, so a broken one is reported before any message arrives.
 */
@Component
public class FixtureTemplateValidator {

    public FixtureTemplateValidator(FixtureRepository repository, ResponseRenderer renderer) {
        repository.getOrigins().stream()
            .flatMap(origin -> repository.getAllByOrigin(origin).stream())
            .forEach(fixture -> {
                renderer.compile(fixture.getResponse());
                if (fixture.getKey() != null) {
                    renderer.compileText(fixture.getKey());
                }
                if (fixture.getHeaders() != null) {
                    fixture.getHeaders().values().forEach(renderer::compileText);
                }
            });
    }
}
