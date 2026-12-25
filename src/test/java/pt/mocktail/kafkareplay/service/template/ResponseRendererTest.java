package pt.mocktail.kafkareplay.service.template;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.Collections;
import java.util.Map;

class ResponseRendererTest {

    private static final String AWKWARD = "say \"hi\" \\ bye\n{ok} <b> & 'x'";

    private final ObjectMapper json = new ObjectMapper();
    private final ResponseRenderer renderer = new ResponseRenderer();

    private String message(Object value) {
        return json.writeValueAsString(Collections.singletonMap("v", value));
    }

    private String render0(String template, String message, String envelope) {
        return renderer.newSession(message, envelope, null, Map.of()).body(template);
    }

    private JsonNode render(String template, String message) {
        return json.readTree(render0(template, message, message));
    }

    @Test
    void escapesValuesForJson() {
        JsonNode out = render("{\"out\": \"{{message.v}}\"}", message(AWKWARD));

        Assertions.assertEquals(AWKWARD, out.get("out").asString());
    }

    @Test
    void jsonStringNestsJsonInsideAString() {
        String template = "{\"entityData\": \"{{#jsonString}}{\"field1\": \"{{message.v}}\"}{{/jsonString}}\"}";

        String inner = render(template, message(AWKWARD)).get("entityData").asString();

        Assertions.assertEquals(AWKWARD, json.readTree(inner).get("field1").asString());
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"a\":\"b\\\"c\"}", "[1,2]", "5", "true", "null"})
    void jsonHelperWritesAnyValue(String value) {
        JsonNode out = render("{\"out\": {{json message.v}} }", "{\"v\":" + value + "}");

        Assertions.assertEquals(json.readTree(value), out.get("out"));
    }

    @Test
    void repeatsABlockForEachElement() {
        String template = "[{{#each message.v}}\"{{this}}\"{{#unless @last}},{{/unless}}{{/each}}]";

        Assertions.assertEquals("[\"a\",\"b\"]", render0(template, "{\"v\":[\"a\",\"b\"]}", "{}"));
    }

    @Test
    void namedUuidsRepeatWithinOneResponseOnly() {
        String template = "{\"a\":\"{{uuid \"id\"}}\",\"b\":\"{{uuid \"id\"}}\",\"c\":\"{{uuid}}\"}";

        JsonNode first = render(template, "{}");
        JsonNode second = render(template, "{}");

        Assertions.assertEquals(first.get("a"), first.get("b"));
        Assertions.assertNotEquals(first.get("a"), first.get("c"));
        Assertions.assertNotEquals(first.get("a"), second.get("a"));
    }

    @Test
    void unnamedUuidsDifferInsideALoop() {
        String result = render0("{{#each message.v}}{{uuid}} {{/each}}", "{\"v\":[\"a\",\"a\"]}", "{}");

        String[] ids = result.trim().split(" ");
        Assertions.assertNotEquals(ids[0], ids[1]);
    }

    @Test
    void exposesTheEnvelopeAndTheCurrentTime() {
        String result = render0("{{envelope.type}} {{now}}", "{}", "{\"type\":\"X\"}");

        Assertions.assertTrue(result.matches("X \\d{4}-\\d\\d-\\d\\dT.*Z"), result);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{{message.nope}}", "{{message.v}}", "{{typo message.v}}"})
    void failsInsteadOfRenderingNothingOrJavaObjects(String template) {
        String message = "{\"v\":{\"a\":1}}";

        Assertions.assertThrows(TemplateException.class, () -> render0(template, message, message));
    }

    @Test
    void rejectsATemplateThatDoesNotCompile() {
        Assertions.assertThrows(TemplateException.class, () -> renderer.compile("{{#each message.v}}"));
    }

    @Test
    void readsTheKeyAndHeadersAndDoesNotEscapeText() {
        var session = renderer.newSession("{}", "{}", "a\"b", Map.of("request-id", "1", "x.y", "<2>"));

        Assertions.assertEquals("a\"b|1|<2>", session.text("{{key}}|{{headers.request-id}}|{{headers.[x.y]}}"));
    }

    @Test
    void sharesNamedUuidsBetweenTheBodyAndTheText() {
        var session = renderer.newSession("{}", "{}", null, Map.of());

        Assertions.assertEquals(session.body("{{uuid \"id\"}}"), session.text("{{uuid \"id\"}}"));
    }
}
