package pt.mocktail.kafkareplay.service.template;

import com.github.jknack.handlebars.Context;
import com.github.jknack.handlebars.EscapingStrategy;
import com.github.jknack.handlebars.Formatter;
import com.github.jknack.handlebars.Handlebars;
import com.github.jknack.handlebars.HandlebarsException;
import com.github.jknack.handlebars.Helper;
import com.github.jknack.handlebars.Options;
import com.github.jknack.handlebars.Template;
import com.jayway.jsonpath.JsonPath;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Renders Handlebars response templates, escaping every value for use inside a JSON string.
 * <p>
 * Templates can read {@code message} (the message, unwrapped from its envelope) and {@code envelope} (as received).
 * Helpers: {@code json}, {@code jsonString}, {@code uuid} and {@code now}.
 */
@Component
public class ResponseRenderer {

    private static final String IDS = "ids";

    private final ObjectMapper json = new ObjectMapper();
    private final Map<String, Template> compiled = new ConcurrentHashMap<>();
    private final Handlebars handlebars = new Handlebars()
        .with((EscapingStrategy) value -> escape(value.toString()))
        .with((Formatter) (value, next) -> {
            if (value instanceof Map || value instanceof Collection) {
                throw new IllegalArgumentException("Use {{json ...}} to write an object or an array");
            }
            return next.format(value);
        });

    public ResponseRenderer() {
        handlebars.registerHelper("json", (Helper<Object>) (value, options) ->
            new Handlebars.SafeString(json.writeValueAsString(value)));
        handlebars.registerHelper("jsonString", (Helper<Object>) (value, options) ->
            new Handlebars.SafeString(escape(options.fn().toString())));
        handlebars.registerHelper("uuid", (Helper<Object>) this::uuid);
        handlebars.registerHelper("now", (Helper<Object>) (value, options) -> Instant.now().toString());
        handlebars.registerHelperMissing((Helper<Object>) (value, options) -> {
            throw new IllegalArgumentException("No value or helper called '" + options.helperName + "'");
        });
    }

    public Template compile(String template) {
        return compiled.computeIfAbsent(template, source -> {
            try {
                return handlebars.compileInline(source);
            } catch (IOException | HandlebarsException e) {
                throw new TemplateException("Invalid response template: " + e.getMessage(), e);
            }
        });
    }

    /**
     * @param template the response template
     * @param message  the json message, without its envelope
     * @param envelope the json as received, the same as message when there is no envelope
     * @return the rendered response
     */
    public String render(String template, String message, String envelope) {
        Template compiledTemplate = compile(template);
        Map<String, Object> model = new HashMap<>();
        model.put("message", JsonPath.parse(message).json());
        model.put("envelope", JsonPath.parse(envelope).json());

        Context context = Context.newContext(model);
        context.data(IDS, new HashMap<String, String>());
        try {
            return compiledTemplate.apply(context);
        } catch (IOException | HandlebarsException e) {
            throw new TemplateException("Could not render response: " + e.getMessage(), e);
        }
    }

    /**
     * A random UUID. Given a name, the same UUID is returned for that name throughout one response.
     */
    private Object uuid(Object name, Options options) {
        // without an argument, Handlebars passes the current context as the first one
        if (name == options.context.model()) {
            return UUID.randomUUID().toString();
        }
        Map<String, String> ids = options.data(IDS);
        return ids.computeIfAbsent(String.valueOf(name), key -> UUID.randomUUID().toString());
    }

    private String escape(String text) {
        String quoted = json.writeValueAsString(text);
        return quoted.substring(1, quoted.length() - 1);
    }
}
