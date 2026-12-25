package pt.mocktail.kafkareplay.persistence;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Collection;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class Fixture {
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
}
