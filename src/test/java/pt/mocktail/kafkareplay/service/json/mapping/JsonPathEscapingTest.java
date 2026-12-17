package pt.mocktail.kafkareplay.service.json.mapping;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import pt.mocktail.kafkareplay.persistence.FixtureMapping;
import pt.mocktail.kafkareplay.persistence.MappingType;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;

class JsonPathEscapingTest {

    private static final String AWKWARD = "say \"hi\" \\ bye\n{ok}";

    private final ObjectMapper json = new ObjectMapper();
    private final JsonPathMapper mapper = new JsonPathMapper();

    private String map(Object value, String template) {
        String message = json.writeValueAsString(java.util.Collections.singletonMap("v", value));
        FixtureMapping mapping = FixtureMapping.builder()
            .type(MappingType.JSON_PATH).tag("v").replacement("$.v").build();
        return mapper.applyMapping(message, template, mapping);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "{\"out\": \"{v}\"}",
        "{\"out\": \"a \\\"quoted\\\" word, then {v}\"}"
    })
    void escapesValuesInsideAString(String template) {
        String out = json.readTree(map(AWKWARD, template)).get("out").asString();

        Assertions.assertTrue(out.endsWith(AWKWARD), out);
    }

    @ParameterizedTest
    @ValueSource(strings = {AWKWARD, "plain"})
    void escapesTwiceInsideJsonNestedInAString(String value) {
        String template = "{\"entityData\": \"{\\\"field1\\\":\\\"{v}\\\"}\"}";

        String inner = json.readTree(map(value, template)).get("entityData").asString();

        Assertions.assertEquals(value, json.readTree(inner).get("field1").asString());
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"out\": {v}}", "{\"out\": \"{v}\"}"})
    void writesObjectsAsJson(String template) {
        String result = map(Map.of("a", "b\"c"), template);

        var out = json.readTree(result).get("out");
        var object = out.isString() ? json.readTree(out.asString()) : out;
        Assertions.assertEquals("b\"c", object.get("a").asString());
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"out\": {v}}"})
    void writesNullAsJsonNull(String template) {
        Assertions.assertTrue(json.readTree(map(null, template)).get("out").isNull());
    }
}
