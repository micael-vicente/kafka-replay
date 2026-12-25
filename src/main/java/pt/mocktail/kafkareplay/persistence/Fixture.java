package pt.mocktail.kafkareplay.persistence;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Collection;
import java.util.Map;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class Fixture {
    /**
     * How the fixture is identified in the journal. Defaults to its file name.
     */
    private String name;
    private String origin;
    private String destination;
    /**
     * JsonPath of the field holding the actual message, for enveloped messages. Null when the message is not enveloped.
     */
    private String envelopeField;
    private Collection<Condition> conditions;
    /**
     * Handlebars template of the response. Either this or responseFile is set in a fixture file.
     */
    private String response;
    /**
     * File holding the response template, relative to the fixtures folder.
     */
    private String responseFile;
    /**
     * Template of the response key. Null, or rendering to nothing, sends no key.
     */
    private String key;
    /**
     * Response headers: name to value template.
     */
    private Map<String, String> headers;
    /**
     * Names of request headers to copy onto the response as they are.
     */
    private Collection<String> copyHeaders;
}
