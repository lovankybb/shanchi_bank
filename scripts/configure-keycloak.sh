#!/usr/bin/env bash
set -euo pipefail

# Idempotent helper to configure Keycloak shanchi_realm / shanchi_be client
# for Shanchi Bank BFF (Client Credentials + Direct Access Grants).

KEYCLOAK_URL="${KEYCLOAK_URL:-http://127.0.0.1:8180}"
KEYCLOAK_ADMIN="${KEYCLOAK_ADMIN:-admin}"
KEYCLOAK_ADMIN_PASSWORD="${KEYCLOAK_ADMIN_PASSWORD:-admin}"
REALM="${KEYCLOAK_REALM:-shanchi_realm}"
CLIENT_ID="${KEYCLOAK_CLIENT_ID:-shanchi_be}"

echo "Fetching master admin token from ${KEYCLOAK_URL}..."
TOKEN=$(curl -fsS -X POST "${KEYCLOAK_URL}/realms/master/protocol/openid-connect/token" \
  -d "client_id=admin-cli" \
  -d "username=${KEYCLOAK_ADMIN}" \
  -d "password=${KEYCLOAK_ADMIN_PASSWORD}" \
  -d "grant_type=password" | python3 -c "import sys, json; print(json.load(sys.stdin)['access_token'])")

python3 - <<PY
import urllib.request, json

kc_url = "${KEYCLOAK_URL}"
realm = "${REALM}"
client_id = "${CLIENT_ID}"
headers = {
    "Authorization": "Bearer ${TOKEN}",
    "Content-Type": "application/json",
}

def req(path, method="GET", body=None):
    r = urllib.request.Request(
        kc_url + path,
        data=json.dumps(body).encode() if body is not None else None,
        headers=headers,
        method=method,
    )
    with urllib.request.urlopen(r, timeout=10) as resp:
        raw = resp.read().decode()
        return resp.status, (json.loads(raw) if raw else None)

_, clients = req(f"/admin/realms/{realm}/clients?clientId={client_id}")
if not clients:
    raise SystemExit(f"Client '{client_id}' not found in realm '{realm}'")

client = clients[0]
cid = client["id"]
client["publicClient"] = False
client["serviceAccountsEnabled"] = True
client["directAccessGrantsEnabled"] = True
client["standardFlowEnabled"] = True

redirects = set(client.get("redirectUris") or [])
redirects.update([
    "http://localhost:3000/*",
    "http://127.0.0.1:3000/*",
    "http://192.168.1.15:3000/*",
])
client["redirectUris"] = sorted(redirects)

origins = set(client.get("webOrigins") or [])
origins.update([
    "http://localhost:3000",
    "http://127.0.0.1:3000",
    "http://192.168.1.15:3000",
])
client["webOrigins"] = sorted(origins)

req(f"/admin/realms/{realm}/clients/{cid}", method="PUT", body=client)
_, secret = req(f"/admin/realms/{realm}/clients/{cid}/client-secret")
print(f"Configured client '{client_id}' in '{realm}':")
print("  directAccessGrantsEnabled = True")
print("  serviceAccountsEnabled    = True")
print(f"  clientSecret              = {secret.get('value')}")
PY
