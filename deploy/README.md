# Deploying OmiWatch on the Azure for Students VM (Ubuntu 22.04 or 24.04)

Run these in an SSH session or in Azure Cloud Shell (portal.azure.com, then the `>_` icon, then
`ssh <user>@<vm-ip>`). Lines starting with `#` are notes, not commands.

## 0. Azure portal (once)
- VM > Networking: add inbound rules for ports **80** and **443** (TCP, any source).
- Port 22 (SSH): limit its rule to your own IP, or remove it and use Cloud Shell / Azure Bastion only.
  Use SSH keys, not passwords.
- VM > Networking > Public IP: set the IP to **Static**, so the address below never changes.

## 1. Free web address (DuckDNS)
- Sign in at https://www.duckdns.org (GitHub login works), create a sub-domain, e.g. `omiwatch`,
  and set its IP to the VM's public IP. You now have `omiwatch.duckdns.org`.

## 2. Install Java 21, Maven, Git and Caddy
```
sudo apt update
sudo apt install -y openjdk-21-jdk-headless maven git
# Caddy (official repo, from caddyserver.com/docs/install):
sudo apt install -y debian-keyring debian-archive-keyring apt-transport-https curl
curl -1sLf 'https://dl.cloudsmith.io/public/caddy/stable/gpg.key' | sudo gpg --dearmor -o /usr/share/keyrings/caddy-stable-archive-keyring.gpg
curl -1sLf 'https://dl.cloudsmith.io/public/caddy/stable/debian.deb.txt' | sudo tee /etc/apt/sources.list.d/caddy-stable.list
sudo chmod o+r /usr/share/keyrings/caddy-stable-archive-keyring.gpg
sudo chmod o+r /etc/apt/sources.list.d/caddy-stable.list
sudo apt update && sudo apt install -y caddy
java -version   # should say 21
```

## 3. Build
The code is on GitHub (JOHNKASANGA/omiwatch). If the repo is private, git asks for a username and a
personal access token (GitHub > Settings > Developer settings > Personal access tokens), not your password.
```
git clone https://github.com/JOHNKASANGA/omiwatch.git
cd omiwatch
mvn -q -DskipTests package
mvn -q test     # optional, takes a few minutes; all tests should pass
```

## 4. Install the app
```
sudo useradd --system --home /var/lib/omiwatch --shell /usr/sbin/nologin omiwatch
sudo mkdir -p /opt/omiwatch /var/lib/omiwatch /etc/omiwatch
sudo cp target/omiwatch-0.1.0.jar /opt/omiwatch/omiwatch.jar
sudo chown omiwatch:omiwatch /var/lib/omiwatch && sudo chmod 700 /var/lib/omiwatch
sudo cp .env.example /etc/omiwatch/omiwatch.env
sudo chmod 600 /etc/omiwatch/omiwatch.env
openssl rand -hex 16    # copy this: it is your EXPORT_TOKEN
sudo nano /etc/omiwatch/omiwatch.env
```
Fill in the values (the file explains each one; keep notes off the value lines, or they become
part of the value):
- `DB_PATH=/var/lib/omiwatch/omiwatch.db`
- `TWILIO_ACCOUNT_SID`, `TWILIO_AUTH_TOKEN` from the Twilio console
- `WEBHOOK_URL=https://<your-subdomain>.duckdns.org/whatsapp`
- `ZONES` = the zone letters or names agreed with the community, e.g. `A,B,C`
- `COORDINATOR_PHONE=whatsapp:+234...` (the coordinator's WhatsApp number)
- `EXPORT_TOKEN` = the openssl value

Start it:
```
sudo cp deploy/omiwatch.service /etc/systemd/system/
sudo systemctl daemon-reload
sudo systemctl enable --now omiwatch
sudo journalctl -u omiwatch -n 30 --no-pager   # "Started", and NO WARN lines (Twilio, zones, coordinator, CSV export)
curl http://127.0.0.1:8080/health              # ok
```

## 5. HTTPS
```
sudo cp deploy/Caddyfile /etc/caddy/Caddyfile
sudo sed -i 's/omiwatch.duckdns.org/<your-subdomain>.duckdns.org/' /etc/caddy/Caddyfile
sudo systemctl reload caddy
curl https://<your-subdomain>.duckdns.org/health   # ok (first call may take ~30 s while the certificate is issued)
```

## 6. Twilio
- Twilio console > Messaging > Try it out > Send a WhatsApp message > Sandbox settings.
- "When a message comes in": `https://<your-subdomain>.duckdns.org/whatsapp`, method **POST**. Save.
- Every test phone must first send the sandbox join code (e.g. `join <two-words>`) to +1 415 523 8886,
  including the coordinator's phone (or it gets no alert prompts). Sandbox sessions expire after a few
  days of silence: re-send the join code before the drill.
- The coordinator's phone only runs commands; it cannot sign up or receive alerts. Test residents with
  other phones.

## 7. First checks (in this order)
1. **24-hour window test (do this first).** From a phone that joined the sandbox, sign up (Hi, YES, 1, zone),
   then wait more than 24 hours without messaging the bot. Trigger an alert for that zone and approve it.
   If that phone gets the alert: free-form alerts work. If not: the pilot needs an approved template or SMS.
2. Sign up 2-3 phones, make one a reporter (coordinator: `REPORTER +234...`), send `WARN A NIMET 2 test`,
   report `A KNEE`, approve with `YES <id>`; every phone in zone A should get the alert, and the
   coordinator should get "sent to N people" with N > 0. If N is 0, sending is not configured (check
   the Twilio values and journalctl); that alert is recorded as SENT and is not retried.
3. Export: `https://<your-subdomain>.duckdns.org/export/summary.csv?token=<EXPORT_TOKEN>`.

## Updating
```
cd ~/omiwatch && git pull && mvn -q -DskipTests package
sudo cp target/omiwatch-0.1.0.jar /opt/omiwatch/omiwatch.jar && sudo systemctl restart omiwatch
```

## Backups (automatic, daily, kept up to 6 days)
Each backup is deleted about 6 days after it is made (`-mmin +8580`, i.e. older than 143 hours), so data
removed by STOP is gone from backups within 7 days. The clean-up runs even if that night's backup fails.
If the VM was off at 02:15, run the `find` part of the line by hand (with sudo) when it is back on.
```
sudo apt install -y sqlite3
sudo install -d -m 700 /var/backups/omiwatch
sudo tee /etc/cron.d/omiwatch-backup >/dev/null <<'CRON'
15 2 * * * root sqlite3 /var/lib/omiwatch/omiwatch.db ".backup /var/backups/omiwatch/omiwatch-$(date +\%F).db"; find /var/backups/omiwatch -name 'omiwatch-*.db' -mmin +8580 -delete
CRON
```
Check the next day: `sudo ls -l /var/backups/omiwatch`.

## Data deletion (when someone sends STOP)
OmiWatch deletes their record and reports at once (the database overwrites deleted rows), and
backups drop them within 7 days. Twilio also keeps message logs and any photos they sent:
- Twilio console > Monitor > Logs > Messaging: filter by their number and delete the messages
  (and attached media).
Twilio is a data processor for this pilot; mention it in the privacy note given to participants
(Nigeria Data Protection Act 2023).

## Export token safety
- Open exports in a private browser tab so the token is not kept in history.
- If an export was opened while the app was down (Caddy may log the failed request), or the link was
  shared, make a new token: `openssl rand -hex 16`, put it in the env file, `sudo systemctl restart omiwatch`.

## Dependency vulnerability check (once, before the pilot)
GitHub: repo > Settings > Code security > enable **Dependabot alerts** (works from a phone).
Or on the VM: `mvn org.owasp:dependency-check-maven:check` (slow the first time), report in
`target/dependency-check-report.html`.

## Logs and troubleshooting
- `sudo journalctl -u omiwatch -f` (no phone numbers or message text are logged).
- Every message gets 403: WEBHOOK_URL must match the Twilio sandbox URL exactly.
- No replies at all: check Caddy (`sudo systemctl status caddy`) and ports 80/443 in Azure.
