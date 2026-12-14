# Plan (slices)

Target: slices 1–9 done by 15 Dec 2026; 16–17 Dec pilot drill + application.

- [x] 1. Skeleton: Spring Boot app, SQLite datasource, GET /health returns "ok", .env.example, .gitignore, README run steps.
- [x] 2. Inbound webhook: POST /whatsapp reads From/Body, verifies Twilio signature, replies TwiML "Got it". Test with sandbox + ngrok. (Automated tests done; live sandbox test pending until deploy.)
- [x] 3. Domain: entities person, report, warning, alert + enums + repositories; zones config list. Also store each MessageSid and ignore repeats (replay protection, security LOW from slice 2).
- [x] 4. Signup flow: router by role/step; consent -> language -> zone; messages_en/yo/pcm.properties. Move slice 2's hard-coded GOT_IT/HELP into the bundles. Use a SignupStep enum instead of the int. Store zones via ZoneProperties.canonical(). Wrap MessageLog.firstTime + processing in one @Transactional service so a processing failure rolls back the SID (security MED from slice 3) with a test where processing throws and the retry is processed. Consent withdrawal must delete the phone from person, report and alert.
- [x] 5. Reporter reports: parse "A KNEE", store MediaUrl0, confirm receipt.
- [x] 6. Alert rule: after each report, evaluate rule, create one PENDING alert, dedupe 2 h. Count DISTINCT reporter phones per zone (one reporter sending twice is not 2 reports).
- [x] 7. Coordinator: REPORTER <phone> command to assign reporters (and a way to remove the role; decide whether that phone's recent reports still count), WARN command (must call AlertRule.evaluate for the zone), prompt coordinator on PENDING, YES/NO handling.
- [x] 8. Broadcast (24-hour window test moved to slice 10, manual on VM) (asynchronous, not in the webhook thread; must not overflow the 500-slot outbound queue for a big zone — send as one task looping over recipients or in batches; set SENT only after sends finish or re-send APPROVED alerts at startup; OutboundDispatcher.queue needs a transaction): Twilio REST send to zone residents in their language; record sent_at, recipients.
- [ ] 9. CSV export: GET /export/{table}.csv?token=...
- [ ] 10. Deploy: jar on Azure VM, systemd, HTTPS, sandbox webhook pointed at VM. Pre-deploy gate. FIRST after deploy, manual: 24-hour window test with real phones (free-form alert to a number silent >24 h); if it fails, use an approved template or SMS. Drill checklist: sandbox participants must re-send the join code (sandbox sessions expire). Decide on SQLite secure_delete + backup retention so STOP truly erases data. DB_PATH=/var/lib/omiwatch/omiwatch.db, dir 0700 owned by service user, UMask=0077 in the unit file.
