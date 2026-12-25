package pt.mocktail.kafkareplay.api;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import pt.mocktail.kafkareplay.persistence.Fixture;
import pt.mocktail.kafkareplay.persistence.FixtureRepository;

import java.util.Collection;

@RestController
@RequiredArgsConstructor
public class FixtureController {

    private final FixtureRepository repository;

    @GetMapping("/fixtures")
    public Collection<Fixture> fixtures() {
        return repository.getAll();
    }
}
