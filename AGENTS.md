# AGENTS.md — kafka-replay

Working notes for anyone building or editing this repo. Read `README.md` for the
user-facing overview; this file is for contributors (including AI agents).

## What this project is

A Spring Boot **mock engine for Kafka**. It listens on a set of topics, matches
each incoming message against declarative **fixtures**, and — when a condition
matches — publishes a templated **mock response** to a destination topic. It is a
development/testing aid: you produce to a topic and get canned downstream
responses instead of hitting real services.

- Java 25 · Spring Boot 4.1.2 · spring-kafka · Jackson · json-path · Lombok
- Apache 2.0
- Currently **WIP** (single handler, no real "replay"/time-travel).

## Build & run

```bash
./gradlew build          # includes EndToEndTest, which runs on an embedded Kafka broker
docker compose up -d     # local Kafka on localhost:9092
./gradlew bootRun
```

Config lives in `src/main/resources/application.yml` (prefix `mock.*`).

### Persistence toggle (`mock.persistence.type`)

Exactly one of these two `@ConditionalOnProperty` beans is active:

| type         | bean              | notes                                                               |
|--------------|-------------------|---------------------------------------------------------------------|
| `MEMORY`     | `NoDBFixtureRepo` | hardcoded `List<Fixture>` in code                                   |
| `FILESYSTEM` | `FileFixtureRepo` | walks `mock.persistence.folder`, parses each `.json` as a `Fixture` |

## Architecture & request flow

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

`EventRouter` keys handlers by `EventHandler.getQualifier()`. The consumer always
routes to `"BASE_HANDLER"`.

## Domain model (`persistence/`)

- `Fixture` — one `origin` → `destination`, optional `envelopeField`, `conditions`, `response` template or `responseFile`.
- `Condition { type, jsonPath, value, values, onEnvelope }`.
- `ConditionType`: `ONE_OF, NOT_EQUAL, EQUAL, NOT_ONE_OF, GREATER_THAN_EQUAL_TO`.

## Condition matchers (`service/json/condition/`)

`MatcherStrategy` builds an `EnumMap<ConditionType, JsonConditionMatcher>` from a
`Set<JsonConditionMatcher>` (constructor-injected). All extend `JsonConditionMatcher`
which reads the attribute via `JsonPath.parse(json).read(jsonPath, String.class)`.
Implement `conditionType()` + `meetsCondition(Condition, String)`.

Matchers present: `Equals`, `NotEquals`, `OneOf`, `NotOneOf`, `GTE` (ISO-8601 timestamps only).
`getAttribute` returns `null` for a missing field; matchers must handle it rather than throw.
Planned (not implemented): `GT, LT, LTE`.

## Response templates (`service/template/`)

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

`ResponseRenderer` owns the Handlebars setup (JSON escaping, helpers). Render errors
are logged and not rethrown, so Kafka doesn't redeliver. `FixtureTemplateValidator`
compiles all templates at startup. Unknown fields in a fixture file fail startup.

## API (`api/`, `journal/`)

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

## Keys and headers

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

## Fixture JSON format (`resources/repo/fixtures/*.json`)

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

`example-fixture.json` is loaded by default and is what `EndToEndTest` drives.

## Known issues / TODOs

- **`GTEMatcher` only compares timestamps**, not numbers.
- **Conditions can't match on the key or headers**, only on the message.
- **Tests are shallow**: `BaseEventHandlerTest` covers little of the condition
  evaluation.

## Conventions

- Package: `pt.mocktail.kafkareplay`.
- Inject dependencies via constructors; classes are `@RequiredArgsConstructor`.
- String-based Kafka (String key/value, StringDeserializer/Serializer).
- Keep new matchers as small `@Component`s registered through `MatcherStrategy`,
  and add template features as helpers in `ResponseRenderer` — don't bypass them.
