package pt.mocktail.kafkareplay.service.json.mapping;

import com.jayway.jsonpath.JsonPath;
import org.springframework.stereotype.Component;
import pt.mocktail.kafkareplay.persistence.FixtureMapping;
import pt.mocktail.kafkareplay.persistence.MappingType;
import tools.jackson.databind.ObjectMapper;

import static pt.mocktail.kafkareplay.service.json.Constants.JSON_END_OBJ;
import static pt.mocktail.kafkareplay.service.json.Constants.JSON_START_OBJ;

/**
 * Replaces a placeholder with the value found somewhere on the json object.
 * <p>
 * Strings are escaped to suit where the placeholder sits, including inside JSON that is itself held in a string.
 * Any other value (object, array, number, boolean, null) is written as JSON.
 */
@Component
public class JsonPathMapper implements JsonMapper {

    private final ObjectMapper json = new ObjectMapper();

    @Override
    public MappingType mappingType() {
        return MappingType.JSON_PATH;
    }

    @Override
    public String applyMapping(String originMessage, String responseTemplate, FixtureMapping mapping) {
        Object value = JsonPath.parse(originMessage).read(mapping.getReplacement());
        String text = value instanceof String string ? string : json.writeValueAsString(value);
        String placeholder = JSON_START_OBJ + mapping.getTag() + JSON_END_OBJ;

        StringBuilder result = new StringBuilder();
        int copied = 0;
        for (int at = responseTemplate.indexOf(placeholder); at >= 0; at = responseTemplate.indexOf(placeholder, copied)) {
            String escaped = text;
            for (int i = stringDepth(responseTemplate.substring(0, at)); i > 0; i--) {
                escaped = escape(escaped);
            }
            result.append(responseTemplate, copied, at).append(escaped);
            copied = at + placeholder.length();
        }
        return result.append(responseTemplate.substring(copied)).toString();
    }

    private String escape(String text) {
        String quoted = json.writeValueAsString(text);
        return quoted.substring(1, quoted.length() - 1);
    }

    /**
     * How many JSON strings enclose the position right after the given text: 0 outside any string, 1 inside a string,
     * 2 inside a string of a JSON object or array that is itself held in a string, and so on.
     */
    private int stringDepth(String before) {
        int opening = -1;
        for (int i = 0; i < before.length(); i++) {
            char c = before.charAt(i);
            if (opening >= 0 && c == '\\') {
                i++;
            } else if (c == '"') {
                opening = opening < 0 ? i : -1;
            }
        }
        if (opening < 0) {
            return 0;
        }

        String content = unescape(before.substring(opening + 1));
        boolean holdsJson = content.stripLeading().startsWith("{") || content.stripLeading().startsWith("[");
        return holdsJson ? 1 + stringDepth(content) : 1;
    }

    /**
     * Removes one level of escaping. Only quotes and backslashes matter for finding where strings start and end.
     */
    private String unescape(String text) {
        return text.replaceAll("\\\\(.)", "$1");
    }
}
