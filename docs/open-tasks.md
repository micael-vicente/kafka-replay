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
- Keep message keys and headers on mocked responses.
- Verification API: did the service under test publish a given message?
- Failure simulation: delays, duplicates, sequences of responses.
- A transport-neutral message model, so Kafka is one adapter.
- Docker image for the mock.
