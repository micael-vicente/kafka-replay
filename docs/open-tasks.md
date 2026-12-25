# Open Tasks

## 1. Testing
- **Condition matchers** – add table‑driven tests for each matcher (`Equals`, `NotEquals`, `OneOf`, `NotOneOf`, `GTE`).
- Verify edge cases (empty values, wrong types, missing fields, etc.).

## 2. Additional Matchers
- Implement the planned `GT`, `LT`, and `LTE` matchers following the existing pattern.

## 3. Event Router Refactor
- Create a registry of `EventHandler`s keyed by qualifier.
- Update `EventRouter` to look up handlers from this registry.
- Update `MockerKafkaConsumer` to request the correct handler based on profile/qualifier.

## 4. Documentation
- Update README.md and AGENTS.md to reflect:
  - Gradle build/run commands.
  - Updated Spring Boot/Java versions.
  - Handler registry explanation.
  - Any new testing or configuration details.

## 5. Miscellaneous
- Ensure the `docs/open-tasks.md` file itself is kept up‑to‑date as tasks are added or completed.
- Review code for any remaining inconsistent injection patterns.
- Consider adding a CI workflow to run tests on every PR.

## 6. Features
- Conditions on the request key and headers.
- A page on top of the journal API.
- Verification: record messages the service under test publishes on topics without fixtures.
- On restart, ignore requests that arrived while the mock was down.
- Failure simulation: delays, duplicates, sequences of responses.
- A transport-neutral message model, so Kafka is one adapter.
- Docker image for the mock.
