# OmiWatch

WhatsApp flood early-warning service. See `.vibe/SPEC.md`.

## Run locally
1. Install Java 21 and Maven 3.6.3+ (Ubuntu's apt `maven` is fine).
2. `cp .env.example .env` and fill in values; load them into your shell (`set -a; . ./.env; set +a`).
3. `mvn spring-boot:run`
4. Check: `curl http://localhost:8080/health` → `ok`

## Local webhook testing
Twilio must reach the app over the internet: run a tunnel (e.g. ngrok) to port 8080, set the sandbox
webhook to `https://<tunnel>/whatsapp`, and set `WEBHOOK_URL` to exactly that URL and
`SERVER_ADDRESS=0.0.0.0` if the tunnel runs on another machine. Otherwise every message gets 403.

## Test
`mvn test`

## Deploy
See `deploy/README.md` (Azure VM, systemd, Caddy HTTPS, Twilio sandbox).
