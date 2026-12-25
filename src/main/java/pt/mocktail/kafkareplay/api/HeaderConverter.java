package pt.mocktail.kafkareplay.api;

import org.springframework.core.convert.converter.Converter;
import org.springframework.stereotype.Component;
import pt.mocktail.kafkareplay.journal.Header;

/**
 * Reads a header request parameter written as name:value. The value may itself contain colons.
 */
@Component
public class HeaderConverter implements Converter<String, Header> {

    @Override
    public Header convert(String source) {
        int separator = source.indexOf(':');
        if (separator < 0) {
            throw new IllegalArgumentException("header must be name:value");
        }
        return new Header(source.substring(0, separator), source.substring(separator + 1));
    }
}
