package pt.mocktail.kafkareplay.service.json.condition;

import com.jayway.jsonpath.JsonPath;
import com.jayway.jsonpath.PathNotFoundException;
import pt.mocktail.kafkareplay.persistence.Condition;
import pt.mocktail.kafkareplay.service.ConditionMatcher;

public abstract class JsonConditionMatcher implements ConditionMatcher {

    /**
     * Reads the attribute targeted by the condition.
     *
     * @return the attribute value, or null when the json has no such field
     */
    protected String getAttribute(Condition condition, String json) {
        try {
            return JsonPath.parse(json).read(condition.getJsonPath(), String.class);
        } catch (PathNotFoundException e) {
            return null;
        }
    }
}
