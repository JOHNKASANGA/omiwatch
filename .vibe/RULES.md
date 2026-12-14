# Rules

## Commands
- install/build: `mvn -q -DskipTests package`
- run: `mvn spring-boot:run` (needs env vars from .env.example)
- test: `mvn -q test`
- lint: `mvn -q verify` (compiler warnings as errors not enforced in v1)

## Conventions
- Package root: `org.omiwatch`; sub-packages: `web` (controllers), `domain` (entities, enums), `repo` (repositories), `service` (router, handlers, rule, notifier), `messaging` (outgoing WhatsApp: MessageSender, Twilio sender, after-commit dispatcher), `config`.
- The user (MEALONE) writes core logic; Claude explains, reviews and writes tests/scaffolding only when asked.
- Every class and non-trivial method has a short comment saying what it does and why.
- No new dependency without asking the user.
- Small methods; enums for fixed values (Role, Level, AlertStatus, Language).
- User-facing message text lives in `messages_<lang>.properties` (coordinator texts: `coordinator.properties`, English only), never hard-coded.
- Times stored as UTC `Instant`.

## Security (non-negotiable)
- Secrets (Twilio SID/token, export token, coordinator phone) only in env vars; `.env` in .gitignore; `.env.example` committed.
- Verify `X-Twilio-Signature` on every POST /whatsapp (except when a test profile disables it).
- Validate every inbound field (phone format, zone in config list, level enum); reject unknown input with a help message.
- Spring Data JPA / parameterised queries only; no string-built SQL.
- Coordinator commands only accepted from the phone in COORDINATOR_PHONE env var.
- CSV export requires a token compared in constant time; return 404 on mismatch.
- No phone numbers or message bodies in INFO logs.
- Errors shown to users carry no stack traces or internals.
- Pin dependency versions (Spring Boot parent pins most).

## Lessons (appended from ERRORS.md)
- Every inbound field named in PLAN is read and validated in the same slice (2026-12-13, slice 2).
- User-facing text may only mention features that exist in SPEC.md (2026-12-13, slice 2).
- With SQLite, never rely on DataIntegrityViolationException for unique-key clashes; catch DataAccessException and re-check the row (2026-12-13, slice 3).
- Keep the empty base messages.properties; without it Spring loads no message bundles (2026-12-13, slice 4).
- Never catch-and-continue a DB error inside a @Transactional method; handle it outside the transaction boundary (2026-12-13, slice 4).
- After scripted edits, grep for the inserted text before reporting it done (2026-12-13, slice 5).
- Never make network calls from a transaction callback (AFTER_COMMIT included); hand them to the outbound executor (2026-12-13, slice 7).
- Claim shared rows with one conditional UPDATE and finish with targeted updates; never save an entity held across slow work (2026-12-13, slice 8).
- Before relying on an exception path, confirm it is reachable with the real component (2026-12-13, slice 8).
