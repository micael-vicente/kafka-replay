package pt.mocktail.kafkareplay.service.template;

/**
 * A response template that could not be compiled or rendered.
 */
public class TemplateException extends RuntimeException {

    public TemplateException(String message, Throwable cause) {
        super(message, cause);
    }
}
