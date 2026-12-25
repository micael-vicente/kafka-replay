package pt.mocktail.kafkareplay.persistence;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import pt.mocktail.kafkareplay.persistence.exception.FileDBInitException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;
import java.util.stream.Stream;

@Slf4j
@Repository
@ConditionalOnProperty(prefix = "mock.persistence", name = "type", havingValue = "FILESYSTEM")
public class FileFixtureRepo implements FixtureRepository {

    private final Map<String, List<Fixture>> fixturesByOrigin;

    public FileFixtureRepo(@Value("${mock.persistence.folder}") String folder) {
        // fail on unknown fields, so a typo or an outdated fixture doesn't load half-configured
        ObjectMapper mapper = JsonMapper.builder()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();
        fixturesByOrigin = new HashMap<>();

        Path current = null;
        try (Stream<Path> paths = Files.walk(Paths.get(folder))) {
            for (Path path : paths.filter(Files::isRegularFile).filter(p -> p.toString().endsWith(".json")).toList()) {
                current = path;
                String fileContent = Files.readString(path);
                Fixture fixture = mapper.readValue(fileContent, Fixture.class);
                validate(fixture, path);
                if (fixture.getName() == null) {
                    fixture.setName(path.getFileName().toString());
                }
                if (fixture.getResponseFile() != null) {
                    fixture.setResponse(Files.readString(Paths.get(folder).resolve(fixture.getResponseFile())));
                }

                List<Fixture> fixtures = Optional.ofNullable(fixturesByOrigin.get(fixture.getOrigin()))
                    .orElse(new ArrayList<>());

                fixtures.add(fixture);
                fixturesByOrigin.put(fixture.getOrigin(), fixtures);
            }
        } catch (IOException | JacksonException e) {
            String message = Optional.ofNullable(current)
                .map(path -> "Failed reading fixture. Filename: " + path.getFileName())
                .orElse("Failed to read fixtures from filesystem");
            throw new FileDBInitException(message, e);
        }

        log.info("Using the filesystem as persistence mechanism");
    }

    @Override
    public Collection<Fixture> getAllByOrigin(String origin) {
        return fixturesByOrigin.getOrDefault(origin, List.of());
    }

    @Override
    public Set<String> getOrigins() {
        return fixturesByOrigin.keySet();
    }

    private void validate(Fixture fixture, Path path) {
        boolean incomplete = fixture.getOrigin() == null
            || fixture.getDestination() == null
            || (fixture.getResponse() == null) == (fixture.getResponseFile() == null)
            || (fixture.getConditions() != null && fixture.getConditions().stream()
                .anyMatch(c -> c.getType() == null || c.getJsonPath() == null));
        if (incomplete) {
            throw new FileDBInitException("Invalid fixture " + path.getFileName()
                + ": origin, destination, one of response or responseFile, and each condition's type and jsonPath are required", null);
        }
    }
}
