#!/usr/bin/env bash
# Puts the alert service on an Ubuntu server, such as a free one at Oracle. Run it on the server itself:
#
#   sudo bash install.sh guardian.example.com [firebase-key.json]
#
# The name has to point at the server already, because the certificate for https is fetched for it. The Firebase key is the
# "service account" file from the Firebase project. Without it everything works, only alerts take up to 15 minutes.
# Running it again updates the service and keeps its data. "sudo bash install.sh --remove" takes it off again.
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd)
[ "$(id -u)" = 0 ] || { echo "Please run it with sudo."; exit 1; }

if [ "${1:-}" = --remove ]; then
  systemctl disable --now guardian 2>/dev/null || true
  rm -f /etc/systemd/system/guardian.service /etc/caddy/sites/guardian.caddy; systemctl daemon-reload; systemctl reload caddy 2>/dev/null || true
  rm -rf /opt/guardian /etc/guardian
  echo "Removed. The stored notes are still in /var/lib/private/guardian. Delete that folder to be rid of them too."; exit 0
fi

name=${1:-}; key=${2:-}
[[ $name =~ ^[a-z0-9.-]+\.[a-z]{2,}(:[0-9]{2,5})?$ ]] || { echo "Usage: sudo bash install.sh <name, like guardian.example.com> [firebase-key.json]"; exit 1; }
port=443; [[ $name == *:* ]] && port=${name##*:}
# Another website on this server would be in the way. It is left alone, and a port behind the name goes around it.
other=$(ss -Hltnp "sport = :$port" | grep -v '"caddy"' | grep -o '"[^"]*"' | head -1 || true)
[ -z "$other" ] || { echo "$other already uses port $port on this server. Try another port, like ${name%%:*}:8443."; exit 1; }
[ -z "$key" ] || python3 -c 'import json,sys; k=json.load(open(sys.argv[1])); assert k["type"]=="service_account" and k["project_id"] and k["private_key"]' "$key" || { echo "$key isn't a Firebase service account file."; exit 1; }

echo "1/4  Caddy, which answers on https"
command -v caddy >/dev/null || { apt-get update -qq; apt-get install -y -qq caddy; }
install -d -m 755 /etc/caddy/sites
grep -qs 'import sites/\*' /etc/caddy/Caddyfile || {
  # Ubuntu's sample page is replaced. Anything else that is there stays.
  if grep -qs 'root \* /usr/share/caddy' /etc/caddy/Caddyfile; then mv /etc/caddy/Caddyfile /etc/caddy/Caddyfile.before-guardian; fi
  echo 'import sites/*' >> /etc/caddy/Caddyfile; }
# Only the service's own path is passed on, and no access log is kept.
cat > /etc/caddy/sites/guardian.caddy <<C
$name {
	request_body {
		max_size 8KB
	}
	handle /v1/* {
		reverse_proxy 127.0.0.1:8787
	}
	handle {
		respond 404
	}
}
C

echo "2/4  The service"
install -d -m 755 /opt/guardian; install -m 644 "$here/guardian_server.py" /opt/guardian/
install -d -m 700 /etc/guardian; if [ -n "$key" ]; then install -m 600 "$key" /etc/guardian/firebase.json; fi
if [ -f /etc/guardian/firebase.json ]; then cred="LoadCredential=firebase.json:/etc/guardian/firebase.json
Environment=FIREBASE_KEY=%d/firebase.json"; else cred=""; fi
cat > /etc/systemd/system/guardian.service <<S
[Unit]
Description=Tessera Guardian's alert service
After=network-online.target
Wants=network-online.target

[Service]
ExecStart=/usr/bin/python3 -I /opt/guardian/guardian_server.py
Environment=PORT=8787
$cred
# It runs as a user of its own that owns nothing but its data, and can't see or change the rest of the server.
DynamicUser=yes
StateDirectory=guardian
RuntimeDirectory=guardian
StateDirectoryMode=0700
RuntimeDirectoryMode=0700
UMask=0077
ProtectSystem=strict
ProtectHome=yes
PrivateTmp=yes
PrivateDevices=yes
ProtectKernelTunables=yes
ProtectKernelModules=yes
ProtectControlGroups=yes
NoNewPrivileges=yes
RestrictAddressFamilies=AF_INET AF_INET6 AF_UNIX
RestrictNamespaces=yes
LockPersonality=yes
SystemCallArchitectures=native
MemoryMax=256M
Restart=always
RestartSec=3

[Install]
WantedBy=multi-user.target
S
systemctl daemon-reload; systemctl enable -q guardian; systemctl restart guardian

echo "3/4  Ports 80 and $port"
# Oracle's Ubuntu turns everything but SSH away in its own firewall. The same two ports also have to be open in the
# subnet's security list on Oracle's website, which only the owner of the account can do.
if command -v netfilter-persistent >/dev/null; then
  for p in 80 $port; do iptables -C INPUT -p tcp --dport $p -m conntrack --ctstate NEW -j ACCEPT 2>/dev/null || iptables -I INPUT 1 -p tcp --dport $p -m conntrack --ctstate NEW -j ACCEPT; done
  netfilter-persistent save >/dev/null
elif command -v ufw >/dev/null && ufw status | grep -q "Status: active"; then ufw allow 80,$port/tcp >/dev/null; fi
caddy validate --adapter caddyfile --config /etc/caddy/Caddyfile >/dev/null 2>&1 || { echo "Caddy doesn't accept its settings:"; caddy validate --adapter caddyfile --config /etc/caddy/Caddyfile || true; exit 1; }
# Right after it was installed, Caddy can still be starting and turn the first request away.
for n in 1 2 3 4 5; do
  systemctl restart caddy 2>/dev/null && break
  [ $n = 5 ] && { echo "Caddy didn't start:"; journalctl -u caddy --no-pager -n 15; exit 1; }
  systemctl reset-failed caddy; sleep 3
done

echo "4/4  Is it there?"
for _ in $(seq 20); do curl -fsS http://127.0.0.1:8787/v1/health >/dev/null 2>&1 && break; sleep .5; done
curl -fsS http://127.0.0.1:8787/v1/health >/dev/null || { echo "The service didn't start. See: journalctl -u guardian"; exit 1; }
for _ in $(seq 20); do curl -fsS "https://$name/v1/health" >/dev/null 2>&1 && { echo "Ready: https://$name"; exit 0; }; sleep 3; done
echo "The service runs, but https://$name doesn't answer yet. Check that the name points here and that ports 80 and $port are open in Oracle's security list."; exit 1
