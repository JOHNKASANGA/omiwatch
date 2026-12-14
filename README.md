# OmiWatch

WhatsApp flood early-warning service. See `.vibe/SPEC.md`.

## Run locally
1. Install Java 21 and Maven 3.9+.
2. `cp .env.example .env` and fill in values; load them into your shell (`set -a; . ./.env; set +a`).
3. `mvn spring-boot:run`
4. Check: `curl http://localhost:8080/health` → `ok`

## Test
`mvn test`

## Deploy
See `deploy/README.md` (Azure VM, systemd, Caddy HTTPS, Twilio sandbox).
