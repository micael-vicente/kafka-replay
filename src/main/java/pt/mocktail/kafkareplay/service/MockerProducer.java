package pt.mocktail.kafkareplay.service;

public interface MockerProducer {

    /**
     * Sends the mock message to its destination.
     *
     * @param message the mock message
     */
    void send(OutgoingMessage message);
}
