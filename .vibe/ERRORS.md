# Errors

<!-- ## <date> <slice>
- Symptom:
- Root cause:
- Fix:
- Lesson: -->

## 2026-12-13 slice 2
- Symptom: spec-reviewer FAIL — webhook ignored From (PLAN says "reads From/Body"); help text advertised a HELP command that does not exist.
- Root cause: built from the plan's headline ("reply Got it") without checking every input the plan names; reply text written without checking SPEC features.
- Fix: validate From (whatsapp:+8-15 digits, else 400) with tests; reworded help text.
- Lesson: every inbound field named in PLAN is read and validated in the same slice; user-facing text may only mention features in SPEC.md.

## 2026-12-13 slice 3
- Symptom: uniqueness test expected DataIntegrityViolationException; got JpaSystemException ("SQLITE_CONSTRAINT_UNIQUE").
- Root cause: Hibernate's community SQLiteDialect does not map SQLite constraint errors to Spring's DataIntegrityViolationException.
- Fix: MessageLog catches DataAccessException and re-checks existence before treating it as a duplicate; test asserts DataAccessException + constraint message.
- Lesson: with SQLite, never rely on DataIntegrityViolationException; check the row exists instead.

## 2026-12-13 slice 4
- Symptom: NoSuchMessageException for every key although messages_en.properties existed.
- Root cause: Spring Boot only auto-configures its MessageSource when the base bundle (messages.properties) exists.
- Fix: added an empty messages.properties.
- Lesson: keep the base messages.properties file; per-language files alone are not loaded.

## 2026-12-13 slice 4 (verifier)
- Symptom: spec-reviewer FAIL — concurrent duplicate MessageSid would get a 500 instead of an empty reply.
- Root cause: MessageLog's catch-and-recheck ran inside MessageRouter's transaction; a failed flush marks the transaction rollback-only, so the commit throws after the catch.
- Fix: MessageLog no longer catches; the (non-transactional) controller catches DataAccessException/TransactionException and re-checks the SID after the rollback.
- Lesson: never catch-and-continue a DB error inside a @Transactional method; handle it outside the transaction boundary.

## 2026-12-13 slice 5 (verifier)
- Symptom: spec-reviewer FAIL — a controller test reported as added did not exist.
- Root cause: a scripted edit's anchor text no longer matched the file, so the insert silently did nothing.
- Fix: added the test; anchors now asserted before inserting.
- Lesson: after scripted edits, grep for the inserted text before reporting it done.

## 2026-12-13 slice 7 (verifier)
- Symptom: security MED — the after-commit Twilio call ran while still holding the only DB connection, so a slow Twilio would block every other webhook.
- Root cause: AFTER_COMMIT listeners run before the transaction's resources are released; pool size is 1.
- Fix: sends are @Async on a bounded executor; short Twilio timeouts.
- Lesson: never make network calls from a transaction callback; hand them to a separate thread.

## 2026-12-13 slice 8 (verifier)
- Symptom: security MED — two broadcasts of one alert could both send; the final save wrote the whole stale row back (could restore a phone cleared by STOP). Spec FAIL — a catch for a full queue could never fire because the rejection handler did not throw; PLAN item ticked before PASS.
- Root cause: read-check-write instead of an atomic conditional update; assumed executor behaviour without checking the handler; ticked early.
- Fix: SENDING claim via conditional UPDATE, targeted markSent; rejection handler throws; PLAN tick only after PASS.
- Lesson: claim shared rows with one conditional UPDATE and finish with targeted updates, never save a long-held entity; verify an exception path is reachable (test it with the real component) before relying on it.
