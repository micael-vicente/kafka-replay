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
  └─ build Event { origin, message }
       │
EventRouter.route("BASE_HANDLER", event)          # hardcodes handler name
       │
BaseEventHandler.handleEvent(event)
  1. repo.getAllByOrigin(origin)  -> Collection<Fixture>
  2. for each fixture: handleFixture()
       a. message = unwrap envelope if the fixture declares envelopeField
       b. envelope conditions must ALL match (Condition::isOnEnvelope) or skip
       c. inner conditions must ALL match, else skip (no response)
       d. apply mappings to response template -> producer.sendMessage(destination, response)
```

`EventRouter` keys handlers by `EventHandler.getQualifier()`. The consumer always
routes to `"BASE_HANDLER"`.

## Domain model (`persistence/`)

- `Fixture` — one `origin` → `destination`, optional `envelopeField`, `conditions`, `mappings`, `response` template.
- `Condition { type, jsonPath, value, values, onEnvelope }`.
- `FixtureMapping { type, tag, replacement, innerBlock, innerMappings }`.
- `ConditionType`: `ONE_OF, NOT_EQUAL, EQUAL, NOT_ONE_OF, GREATER_THAN_EQUAL_TO`.
- `MappingType`: `CONSTANT, JSON_PATH, UUID, FOR_EACH, CURR_TIMESTAMP`.

## Condition matchers (`service/json/condition/`)

`MatcherStrategy` builds an `EnumMap<ConditionType, JsonConditionMatcher>` from a
`Set<JsonConditionMatcher>` (constructor-injected). All extend `JsonConditionMatcher`
which reads the attribute via `JsonPath.parse(json).read(jsonPath, String.class)`.
Implement `conditionType()` + `meetsCondition(Condition, String)`.

Matchers present: `Equals`, `NotEquals`, `OneOf`, `NotOneOf`, `GTE` (ISO-8601 timestamps only).
`getAttribute` returns `null` for a missing field; matchers must handle it rather than throw.
Planned (not implemented): `GT, LT, LTE`.

## Mappers (`service/json/mapping/`)

`MappingStrategy` builds an `EnumMap<MappingType, JsonMapper>` from a
`Set<JsonMapper>` (constructor-injected). All implement `JsonMapper`
(extends `Mapper`), which has `mappingType()` +
`applyMapping(String originMessage, String responseTemplate, FixtureMapping)`.

Each mapper replaces the placeholder `{<tag>}` in `responseTemplate`:

- `CONSTANT` → literal `replacement`
- `JSON_PATH` → value read from `originMessage` via `replacement` as a JsonPath;
  strings are escaped according to how many JSON strings enclose the placeholder,
  other values are written as JSON
- `UUID` → `UUID.randomUUID()`
- `CURR_TIMESTAMP` → `Instant.now()`
- `FOR_EACH` → repeats an `innerBlock` once per element of an array in
  `originMessage` (count via `replacement + ".length()"`), applying
  `innerMappings` with index substituted as `[i]`

## Fixture JSON format (`resources/repo/fixtures/*.json`)

```json
{
  "origin": "greeting.requests",
  "destination": "greeting.responses",
  "mappings": [ { "type": "CONSTANT", "tag": "greeting", "replacement": "Hello world!" } ],
  "conditions": [ { "type": "EQUAL", "jsonPath": "$.request", "value": "greet" } ],
  "response": "{\"greeting\": \"{greeting}\"}"
}
```

`example-fixture.json` is loaded by default and is what `EndToEndTest` drives.

## Known issues / TODOs

- **`GTEMatcher` only compares timestamps**, not numbers.
- **Escaping gaps**: `CONSTANT` replacements are inserted as written, and a `FOR_EACH` block placed inside a string
  is not escaped for that outer string.
- **Keys and headers are dropped** on the mocked response.
- **Tests are shallow**: `BaseEventHandlerTest` mocks every collaborator (asserts
  "no interactions" only). Mapper tests mostly assert non-empty output. The
  riskiest code (mapping + condition evaluation) is the least covered.

## Conventions

- Package: `pt.mocktail.kafkareplay`.
- Inject dependencies via constructors; classes are `@RequiredArgsConstructor`.
- String-based Kafka (String key/value, StringDeserializer/Serializer).
- Keep new matchers/mappers as small `@Component`s implementing the interfaces and
  registered through the existing `*Strategy` registries — don't bypass them.
