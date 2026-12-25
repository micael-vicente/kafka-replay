package pt.mocktail.kafkareplay.persistence;

import java.util.Collection;
import java.util.Set;

public interface FixtureRepository {
    Collection<Fixture> getAllByOrigin(String origin);

    /**
     * @return every origin that has at least one fixture
     */
    Set<String> getOrigins();

    /**
     * @return every fixture, grouped by origin
     */
    default Collection<Fixture> getAll() {
        return getOrigins().stream()
            .sorted()
            .flatMap(origin -> getAllByOrigin(origin).stream())
            .toList();
    }
}
