# ⏯️ kafka-replay - Kafka Mock Engine

A Spring Boot mock engine for Kafka that listens on topics, matches incoming messages against declarative fixtures, and
publishes canned responses to destination topics. This is a development/testing aid that allows you to test event-driven
applications without hitting real services.

## 📖 What This Project Is

kafka-replay is a **mocking engine** for Apache Kafka that enables you to:

- Produce messages to Kafka topics
- Have the system match those messages against configured fixtures
- Receive canned downstream responses instead of hitting real services
- Test your event-driven applications in isolation

## 🏗️ Requirements

- Java 25
- Gradle (wrapper provided)
- Apache Kafka
- Spring Boot 4.1.2
- Jackson, json-path, Lombok

## 🛠️ How to Build

```bash
./gradlew build
```

## ▶️ How to Run

Start a local Kafka, then the mock:

```bash
docker compose up -d
```

```bash
./gradlew bootRun
```

Compose also starts [Kafbat UI](http://localhost:8089) on port 8089, where you can browse topics and produce messages.

By default fixtures are read from `src/main/resources/repo/fixtures/`, and the mock listens on every `origin` topic
they declare. Fixtures are loaded at startup.

### Try the example fixture

With the mock running, send a request:

```bash
echo '{"request":"greet"}' | docker compose exec -T kafka /opt/kafka/bin/kafka-console-producer.sh --bootstrap-server localhost:9092 --topic greeting.requests
```

Then read the mocked response:

```bash
docker compose exec kafka /opt/kafka/bin/kafka-console-consumer.sh --bootstrap-server localhost:9092 --topic greeting.responses --from-beginning --max-messages 1
```

### In-Memory Persistence

To use the fixture hardcoded in `NoDBFixtureRepo` instead:

```bash
./gradlew bootRun --args="--mock.persistence.type=MEMORY"
```

## 🔎 API

The mock serves a read-only view of itself on `http://localhost:8080`:

| Request | Result |
|---|---|
| `GET /fixtures` | the loaded fixtures |
| `GET /journal` | received messages, newest first: what each fixture did (`MATCHED`, `NOT_MATCHED` or `FAILED`), why, and the response |
| `GET /journal?topic=…&key=…&header=name:value&since=…` | the same, filtered; `since` is an instant such as `2026-01-31T10:15:00Z` |
| `DELETE /journal` | clears the journal, so a test can start clean |

The journal is kept in memory, limited to `mock.journal.size` messages (500 by default), and is lost on restart.
The API has no authentication, so the server only listens on `127.0.0.1` (`server.address`).
A response in the journal is what was handed to Kafka; a failure to publish it only shows in the logs.

## 📁 Fixture Files

Fixtures are defined as JSON files that describe how messages should be matched and what responses should be generated.

### Example Fixture

```json
{
  "origin": "greeting.requests",
  "destination": "greeting.responses",
  "conditions": [
    {
      "type": "EQUAL",
      "jsonPath": "$.request",
      "value": "greet"
    }
  ],
  "response": "{\"greeting\": \"Hello world!\"}"
}
```

### Fixture Structure

- **name** (optional): How the fixture appears in the journal; the file name by default
- **origin**: The Kafka topic to listen on
- **destination**: The Kafka topic to send the mock response to
- **envelopeField** (optional): JSONPath of the field holding the actual message, for enveloped messages. Conditions
  with `onEnvelope: true` are checked against the whole message; everything else against the inner one
- **conditions**: When to apply this fixture (matching rules)
- **response** or **responseFile**: Template of the response message (exactly one of the two)
- **key**, **headers**, **copyHeaders** (optional): Key and headers of the response, see below

### Response Templates

A response is a [Handlebars](https://github.com/jknack/handlebars.java) template, written inline in `response` or in its
own file named by `responseFile` (relative to the fixtures folder). Templates are checked at startup.

| Expression | Result |
|---|---|
| `{{message.id}}` | a value from the message (without its envelope), escaped for a JSON string |
| `{{envelope.eventType}}` | a value from the message as received |
| `{{json message.items}}` | any value written as JSON: object, array, number, boolean or null |
| `{{#jsonString}}…{{/jsonString}}` | the block, escaped so that JSON can be held inside a string |
| `{{uuid}}` / `{{uuid "order"}}` | a random UUID; a name gives the same one throughout a response |
| `{{now}}` | the current time (ISO-8601) |
| `{{#each message.items}}…{{/each}}` | repeats the block; `{{#unless @last}},{{/unless}}` adds separators |

```handlebars
{
  "greeting": "Hello {{message.name}}",
  "entityData": "{{#jsonString}}{"name": "{{message.name}}"}{{/jsonString}}"
}
```

- A missing or `null` value in `{{…}}` is an error: it is logged and no response is sent. `{{json …}}` writes `null` for both.
- Leave a space between a closing `}}` and a JSON `}`: `{"n": {{json message.n}} }`.

### Keys and Headers

`key` and `headers` set the key and headers of the response, and `copyHeaders` names request headers to pass through.
Nothing is copied unless the fixture asks for it.

```json
{
  "key": "{{key}}",
  "copyHeaders": ["correlationId"],
  "headers": { "in-reply-to": "{{headers.request-id}}", "mocked-by": "kafka-replay" }
}
```

- `key` and header values are templates too, but are not JSON-escaped. `{{uuid "name"}}` matches the one in the body.
- A missing `{{key}}` or header is an error, like any missing value. `{{#if key}}{{key}}{{/if}}` makes it optional.
- A key that renders to nothing sends no key. A missing `copyHeaders` header is skipped.
- A header set in `headers` replaces a copied one of the same name.

### Condition Types

- `EQUAL`: Match exactly
- `NOT_EQUAL`: Don't match exactly
- `ONE_OF`: Match any value from a set
- `NOT_ONE_OF`: Don't match any value from a set
- `GREATER_THAN_EQUAL_TO`: The message timestamp is at or after `value` (ISO-8601 timestamps only)

A field missing from the message never raises an error: `EQUAL`, `ONE_OF` and `GREATER_THAN_EQUAL_TO` don't match
it, while `NOT_EQUAL` and `NOT_ONE_OF` do.

## 🏗️ Architecture

```
MockerKafkaConsumer (@KafkaListener on the fixtures' origin topics, concurrency 3)
  └─ build Event { origin, message, key, headers }
       │
EventRouter.route("BASE_HANDLER", event)          # hardcodes handler name
       │
BaseEventHandler.handleEvent(event)
  1. repo.getAllByOrigin(origin)  -> Collection<Fixture>
  2. for each fixture: handleFixture()
       a. message = unwrap envelope if the fixture declares envelopeField
       b. envelope conditions must ALL match (Condition::isOnEnvelope) or skip
       c. inner conditions must ALL match, else skip (no response)
       d. render the response template -> producer.sendMessage(destination, response)
```

## 📚 Domain Model

### Fixture

- `origin`: Source topic
- `destination`: Destination topic
- `envelopeField`: Where the inner message is, if enveloped
- `conditions`: Matching rules for when to use this fixture
- `response` / `responseFile`: Template for output message
- `key` / `headers` / `copyHeaders`: Key and headers of the output message

### Condition

- `type`: Type of matching (EQUAL, NOT_EQUAL, etc.)
- `jsonPath`: JSONPath expression to extract value from message
- `value`: Single value to match against
- `values`: Set of values to match against (for ONE_OF, NOT_ONE_OF)
- `onEnvelope`: Whether to check the envelope or inner message

## 🧪 Testing

The project includes comprehensive tests covering:

- Base event handling
- Response templates (escaping, helpers, loops, errors)
- Condition matching (equals, not equals, one of, not one of, greater than equal)
- An end-to-end run of the example fixture against an embedded Kafka broker (no Docker needed)

## ⚠️ Known Issues / TODOs

- **Timestamps only**: `GREATER_THAN_EQUAL_TO` can't compare numbers.
- **Conditions can't match on the key or headers**, only on the message.
- **Tests are shallow**: Condition evaluation inside `BaseEventHandler` is barely covered.

## 📝 Conventions

- Package: `pt.mocktail.kafkareplay`
- Inject dependencies via constructors; classes are `@RequiredArgsConstructor`
- String-based Kafka (String key/value, StringDeserializer/Serializer)
- Keep new matchers as small `@Component`s registered through `MatcherStrategy`; add template features as helpers in
  `ResponseRenderer`

## 📝 License

This project is licensed under the Apache 2.0 License - see the [LICENSE](LICENSE) file for details.

## 🤝 Contributing

Contributions are welcome! Please read the [AGENTS.md](AGENTS.md) file for development guidelines and contribution
information.