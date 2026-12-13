# Decisions

- 2026-12-11: Java + Spring Boot — user's main language (KIYUM, Java dev job goal).
- 2026-12-11: SQLite single file — no DB server on the free VM; file copy = backup.
- 2026-12-11: Twilio WhatsApp sandbox — free, no card, no Meta business approval for the demo. Risk: 24-hour window for business-initiated messages; test in slice 8, SMS fallback if needed.
- 2026-12-11: Coordinator approves by WhatsApp reply, no web UI — user has no HTML/CSS experience; keeps v1 small.
- 2026-12-11: Alerts need 2 reports in 30 min or 1 report + active warning, plus human approval — prevents false alarms from a single or prank report.
- 2026-12-13: Framed globally, Lagos as first pilot — judges score evidence; pilot must be where founder can work in person.
- 2026-12-13: Spring Boot 4.1.2 (current stable line, OSS support to Jul 2027); Boot 4 starter names: spring-boot-starter-webmvc, spring-boot-starter-webmvc-test.
- 2026-12-13: spring.jpa.hibernate.ddl-auto=update — tables follow entities automatically during the pilot; revisit (migrations) if the schema must change with real data in it.
- 2026-12-13: Slice 2 reply strings (GOT_IT, HELP) hard-coded in WhatsAppWebhookController until slice 4 adds messages_<lang>.properties; slice 4 must move them.
- 2026-12-13: Signed request with malformed/missing From -> 400 (Twilio always sends a valid From, so this only hits forged-but-signed or misconfigured traffic).
- 2026-12-13: Replay protection by Twilio MessageSid (primary key in inbound_message); repeats get an empty TwiML reply. Missing/malformed MessageSid -> 400.
- 2026-12-13: ZONES has no default; empty list fails closed and logs a startup warning. Zones stored in their configured spelling (ZoneProperties.canonical).
- 2026-12-13 (slice 4): No Person row until the user replies YES; SignupStep is LANGUAGE/ZONE/DONE (consent implicit). Accepts YES/Y and 1/2/3 or language names.
- 2026-12-13 (slice 4): STOP (case/punctuation-insensitive) deletes person and their reports, keeps alert rows but clears approved_by.
- 2026-12-13 (slice 4): Slice 2 GOT_IT/HELP removed rather than moved: empty/unknown input now gets the current signup question, the welcome, or the status reply (closes the slice 2 deferral).
- 2026-12-13 (slice 4): Role routing deferred — reporters handled in slice 5, coordinator in slice 7 (reporters assigned by coordinator command REPORTER <phone>).
- 2026-12-13 (slice 4): Yorùbá and Pidgin texts are drafts; a native speaker from the pilot community must check them before the drill.
- 2026-12-13 (slice 4): Duplicate-SID race is resolved in the controller: on a DB/transaction failure, if the SID exists the reply is empty; otherwise 500 and Twilio retries.
