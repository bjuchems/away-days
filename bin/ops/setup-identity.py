"""Exchange temporary master-realm access for the setup job's create-realm role."""

import base64
import json
import os
import sys
from pathlib import Path
from urllib.error import HTTPError, URLError
from urllib.parse import urlencode
from urllib.request import build_opener, ProxyHandler, Request

root = Path(os.environ["AD_ROOT"])
base = "http://127.0.0.1:" + os.environ["AD_PORT"]
http = build_opener(ProxyHandler({}))
admin = "/admin/realms/master"
setup = "away-days-setup"
bootstrap = "away-days-bootstrap"


def request(method, path, body=None, token=None, form=False):
    headers = {"Host": os.environ["AD_HOST"] + ":" + os.environ["AD_PORT"]}
    if token:
        headers["Authorization"] = "Bearer " + token
    if body is not None:
        headers["Content-Type"] = "application/x-www-form-urlencoded" if form else "application/json"
        body = (urlencode(body) if form else json.dumps(body)).encode()
    with http.open(Request(base + path, body, headers, method=method), timeout=15) as response:
        data = response.read()
        return json.loads(data) if data else None


def read_secret(name):
    return (root / "secrets" / name).read_text().rstrip("\n")


def access(client, secret):
    try:
        result = request("POST", "/realms/master/protocol/openid-connect/token",
                         {"grant_type": "client_credentials", "client_id": client,
                          "client_secret": secret}, form=True)
        return result["access_token"]
    except HTTPError as error:
        if error.code in (400, 401):
            return None
        raise


def can_provision_realms(token):
    if not token:
        return False
    # This token came directly from the loopback token endpoint.
    payload = token.split(".")[1]
    claims = json.loads(base64.urlsafe_b64decode(payload + "=" * (-len(payload) % 4)))
    if "create-realm" not in claims.get("realm_access", {}).get("roles", []):
        return False
    try:
        request("GET", "/admin/serverinfo", token=token)
    except HTTPError as error:
        if error.code in (401, 403):
            return False
        raise
    return True


def exact_client(client, token):
    return next((entry for entry in request("GET", admin + "/clients?clientId=" + client, token=token)
                 if entry["clientId"] == client), None)


def main():
    secret = read_secret("setup-client-secret")
    temporary = access(bootstrap, read_secret("bootstrap-client-secret"))
    if temporary is None:
        if can_provision_realms(access(setup, secret)):
            return
        sys.exit("Keycloak rejected the saved setup credentials. Restore them or recover administrative access.")

    client = exact_client(setup, temporary)
    if client is None:
        request("POST", admin + "/clients", {
            "clientId": setup, "protocol": "openid-connect", "secret": secret,
            "publicClient": False, "serviceAccountsEnabled": True,
            "standardFlowEnabled": False, "directAccessGrantsEnabled": False,
        }, temporary)
        client = exact_client(setup, temporary)
    scopes = request("GET", admin + "/client-scopes", token=temporary)
    admin_scope = next(scope for scope in scopes if scope["name"] == "kc-admin-api")
    client_path = admin + "/clients/" + client["id"]
    request("PUT", client_path + "/default-client-scopes/" + admin_scope["id"], token=temporary)
    account = request("GET", client_path + "/service-account-user", token=temporary)
    role = request("GET", admin + "/roles/create-realm", token=temporary)
    request("POST", admin + "/users/" + account["id"] + "/role-mappings/realm", [role], temporary)
    if not can_provision_realms(access(setup, secret)):
        sys.exit("Durable setup access verification failed. Temporary access is retained for retry.")
    old = exact_client(bootstrap, temporary)
    request("DELETE", admin + "/clients/" + old["id"], token=temporary)


if __name__ == "__main__":
    try:
        main()
    except HTTPError as error:
        sys.exit(f"Keycloak setup failed (HTTP {error.code}). Retry install after resolving the error.")
    except (URLError, OSError, ValueError, KeyError, TypeError, IndexError, StopIteration):
        sys.exit("Keycloak setup failed to validate its response or read its credentials.")
