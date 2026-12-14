# Deploying OmiWatch on the Azure for Students VM (Ubuntu)

Run these in an SSH session or in Azure Cloud Shell (portal.azure.com, then the `>_` icon, then
`ssh <user>@<vm-ip>`). Lines starting with `#` are notes, not commands.

## 0. Azure portal (once)
- VM > Networking: add inbound rules for ports **80** and **443** (TCP, any source). Keep 22 for SSH.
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
Fill in (no quotes, no spaces around `=`):
```
PORT=8080
DB_PATH=/var/lib/omiwatch/omiwatch.db
TWILIO_ACCOUNT_SID=AC...                (Twilio console)
TWILIO_AUTH_TOKEN=...                   (Twilio console)
TWILIO_WHATSAPP_FROM=whatsapp:+14155238886
WEBHOOK_URL=https://omiwatch.duckdns.org/whatsapp
ZONES=A,B,C                             (letters or names agreed with the community)
COORDINATOR_PHONE=whatsapp:+234...      (coordinator's WhatsApp number)
EXPORT_TOKEN=<the openssl value>
```
Start it:
```
sudo cp deploy/omiwatch.service /etc/systemd/system/
sudo systemctl daemon-reload
sudo systemctl enable --now omiwatch
sudo journalctl -u omiwatch -n 30 --no-pager   # look for "Started" and no WARN about Twilio/zones/coordinator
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
- Every test phone must first send the sandbox join code (e.g. `join <two-words>`) to +1 415 523 8886.
  Sandbox sessions expire after a few days of silence: re-send the join code before the drill.

## 7. First checks (in this order)
1. **24-hour window test (do this first).** From a phone that joined the sandbox, sign up (Hi, YES, 1, zone),
   then wait more than 24 hours without messaging the bot. Trigger an alert for that zone and approve it.
   If that phone gets the alert: free-form alerts work. If not: the pilot needs an approved template or SMS.
2. Sign up 2-3 phones, make one a reporter (coordinator: `REPORTER +234...`), send `WARN A NIMET 2 test`,
   report `A KNEE`, approve with `YES <id>`; every phone in zone A should get the alert.
3. Export: `https://<your-subdomain>.duckdns.org/export/summary.csv?token=<EXPORT_TOKEN>`.

## Updating
```
cd ~/omiwatch && git pull && mvn -q -DskipTests package
sudo cp target/omiwatch-0.1.0.jar /opt/omiwatch/omiwatch.jar && sudo systemctl restart omiwatch
```

## Backups (daily during the pilot)
```
sudo systemctl stop omiwatch && sudo cp /var/lib/omiwatch/omiwatch.db ~/omiwatch-$(date +%F).db && sudo systemctl start omiwatch
```
Keep at most 7 backups and delete older ones: STOP requests must not live on in old copies for long.

## Logs and troubleshooting
- `sudo journalctl -u omiwatch -f` (no phone numbers or message text are logged).
- Every message gets 403: WEBHOOK_URL must match the Twilio sandbox URL exactly.
- No replies at all: check Caddy (`sudo systemctl status caddy`) and ports 80/443 in Azure.
