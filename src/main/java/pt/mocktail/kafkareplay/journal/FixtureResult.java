package pt.mocktail.kafkareplay.journal;

import java.util.List;

/**
 * What one fixture did with a message.
 *
 * @param fixture  the fixture's name
 * @param outcome  whether it matched
 * @param reason   why it did not match or failed, null when it matched
 * @param response what was handed to the producer, null unless it matched
 */
public record FixtureResult(String fixture, Outcome outcome, String reason, Response response) {

    public record Response(String destination, String key, String value, List<Header> headers) {
    }

    public static FixtureResult matched(String fixture, Response response) {
        return new FixtureResult(fixture, Outcome.MATCHED, null, response);
    }

    public static FixtureResult notMatched(String fixture, String reason) {
        return new FixtureResult(fixture, Outcome.NOT_MATCHED, reason, null);
    }

    public static FixtureResult failed(String fixture, String reason) {
        return new FixtureResult(fixture, Outcome.FAILED, reason, null);
    }
}
