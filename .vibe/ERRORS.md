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
