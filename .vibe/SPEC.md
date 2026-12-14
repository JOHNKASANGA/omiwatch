# OmiWatch

## Purpose
WhatsApp flood early-warning service for flood-prone informal settlements. Combines official forecasts (NiMet/NIHSA, entered by a coordinator) with street reports from trained community reporters, and sends street-level alerts in the resident's language after a coordinator approves. Built for the Allianz x Social Shifters MoveNow Social Innovation Challenge 2026 (deadline 18 Dec 2026, 17:00 UTC). First pilot: one Lagos community.

## Users
- Resident: signs up, receives alerts. (Reporting blocked drains/rising water by residents is deferred past v1; see DECISIONS 2026-12-13 slice 5.)
- Reporter: trained community member, sends zone + water level (+ optional photo).
- Coordinator: enters official warnings, approves or rejects alerts, exports logs.

## Core features (MVP)
1. WhatsApp signup: consent, language (en / yo / pcm), zone.
2. Reporter submission: zone + level (ANKLE, KNEE, WAIST) + optional photo.
3. Alert rule: >=2 reports in a zone within 30 min, OR 1 report + active warning; no repeat alert for a zone within 2 h. One report alone never alerts.
4. Coordinator commands over WhatsApp: WARN, YES <id>, NO <id>; bot prompts coordinator on each PENDING alert.
5. Broadcast approved alert to everyone signed up in the zone (residents and reporters), in their language, with 3-step checklist.
6. CSV export of people, reports, warnings, alerts and a summary of counts (phones masked), protected by a secret token.

## Out of scope (v1)
- Own flood model, native app, insurance/payouts, all-of-Lagos coverage, sensors/hardware, web UI for coordinator.

## Stack
Java 21, Spring Boot (Web, Data JPA), SQLite (single file), Twilio WhatsApp sandbox + Twilio Java SDK, Maven, ngrok for local testing.

## Deploy target
Azure for Students Linux VM, systemd service, HTTPS via free subdomain + Caddy (ngrok as fallback for demo).

## Data stored (sensitive fields marked *)
- person: phone*, role, language, zone, signup_step, consent_at, created_at
- report: reporter_phone*, zone, level, photo_url, created_at
- warning: zone, source, text, valid_until, created_at
- alert: zone, reason, status, approved_by*, created_at, sent_at, recipients
