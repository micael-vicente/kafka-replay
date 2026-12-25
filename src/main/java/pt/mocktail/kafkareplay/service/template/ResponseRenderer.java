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
 * Renders Handlebars response templates. In bodies every value is escaped for use inside a JSON string.
 * <p>
 * Templates can read {@code message} (the message, unwrapped from its envelope) and {@code envelope} (as received).
 * Helpers: {@code json}, {@code jsonString}, {@code uuid} and {@code now}.
 */
@Component
public class ResponseRenderer {

    private static final String IDS = "ids";

    private final ObjectMapper json = new ObjectMapper();
    private final Map<String, Template> compiledBodies = new ConcurrentHashMap<>();
    private final Map<String, Template> compiledTexts = new ConcurrentHashMap<>();
    /**
     * For response bodies: values are escaped for a JSON string.
     */
    private final Handlebars bodies = handlebars(value -> escape(value.toString()));
    /**
     * For keys and header values: values are written as they are.
     */
    private final Handlebars texts = handlebars(EscapingStrategy.NOOP);

    public Template compile(String template) {
        return compile(bodies, compiledBodies, template);
    }

    public Template compileText(String template) {
        return compile(texts, compiledTexts, template);
    }

    /**
     * @param message  the json message, without its envelope
     * @param envelope the json as received, the same as message when there is no envelope
     * @param key      the request key, may be null
     * @param headers  the request headers
     * @return what is needed to render the parts of one response
     */
    public Session newSession(String message, String envelope, String key, Map<String, String> headers) {
        Map<String, Object> model = new HashMap<>();
        model.put("message", JsonPath.parse(message).json());
        model.put("envelope", JsonPath.parse(envelope).json());
        model.put("key", key);
        model.put("headers", headers);

        Context context = Context.newContext(model);
        context.data(IDS, new HashMap<String, String>());
        return new Session(context);
    }

    /**
     * Renders the parts of one response, so that a named uuid is the same in all of them.
     */
    public class Session {

        private final Context context;

        private Session(Context context) {
            this.context = context;
        }

        public String body(String template) {
            return apply(compile(template));
        }

        public String text(String template) {
            return apply(compileText(template));
        }

        private String apply(Template template) {
            try {
                return template.apply(context);
            } catch (IOException | HandlebarsException e) {
                throw new TemplateException("Could not render response: " + e.getMessage(), e);
            }
        }
    }

    private Handlebars handlebars(EscapingStrategy escaping) {
        Handlebars handlebars = new Handlebars()
            .with(escaping)
            .with((Formatter) (value, next) -> {
                if (value instanceof Map || value instanceof Collection) {
                    throw new IllegalArgumentException("Use {{json ...}} to write an object or an array");
                }
                return next.format(value);
            });
        handlebars.registerHelper("json", (Helper<Object>) (value, options) ->
            new Handlebars.SafeString(json.writeValueAsString(value)));
        handlebars.registerHelper("jsonString", (Helper<Object>) (value, options) ->
            new Handlebars.SafeString(escape(options.fn().toString())));
        handlebars.registerHelper("uuid", (Helper<Object>) this::uuid);
        handlebars.registerHelper("now", (Helper<Object>) (value, options) -> Instant.now().toString());
        handlebars.registerHelperMissing((Helper<Object>) (value, options) -> {
            throw new IllegalArgumentException("No value or helper called '" + options.helperName + "'");
        });
        return handlebars;
    }

    private Template compile(Handlebars handlebars, Map<String, Template> cache, String template) {
        return cache.computeIfAbsent(template, source -> {
            try {
                return handlebars.compileInline(source);
            } catch (IOException | HandlebarsException e) {
                throw new TemplateException("Invalid template: " + e.getMessage(), e);
            }
        });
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
