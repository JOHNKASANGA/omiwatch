# Plan (slices)

Target: slices 1–9 done by 15 Dec 2026; 16–17 Dec pilot drill + application.

- [x] 1. Skeleton: Spring Boot app, SQLite datasource, GET /health returns "ok", .env.example, .gitignore, README run steps.
- [x] 2. Inbound webhook: POST /whatsapp reads From/Body, verifies Twilio signature, replies TwiML "Got it". Test with sandbox + ngrok. (Automated tests done; live sandbox test pending until deploy.)
- [ ] 3. Domain: entities person, report, warning, alert + enums + repositories; zones config list. Also store each MessageSid and ignore repeats (replay protection, security LOW from slice 2).
- [ ] 4. Signup flow: router by role/step; consent -> language -> zone; messages_en/yo/pcm.properties. Move slice 2's hard-coded GOT_IT/HELP into the bundles.
- [ ] 5. Reporter reports: parse "A KNEE", store MediaUrl0, confirm receipt.
- [ ] 6. Alert rule: after each report, evaluate rule, create one PENDING alert, dedupe 2 h.
- [ ] 7. Coordinator: WARN command, prompt coordinator on PENDING, YES/NO handling.
- [ ] 8. Broadcast: Twilio REST send to zone residents in their language; record sent_at, recipients. Test 24-hour window behaviour.
- [ ] 9. CSV export: GET /export/{table}.csv?token=...
- [ ] 10. Deploy: jar on Azure VM, systemd, HTTPS, sandbox webhook pointed at VM. Pre-deploy gate.
