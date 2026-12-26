"""App Store Connect with the upload key, for ios-testflight.yml. Prints what is wrong, never a value.

asc.py check           the three values look right and Apple accepts them (before the long build)
asc.py wait <build>    until Apple has processed this build number
Needs ASC_KEY_ID, ASC_ISSUER_ID and ASC_KEY_P8. Reads only; the upload itself is xcodebuild's.
"""
import base64
import json
import os
import re
import subprocess
import sys
import tempfile
import time
import urllib.error
import urllib.request

APP = "com.aegeanworks.gozet"
KEY, ISSUER, P8 = (os.environ.get(n, "").strip() for n in ("ASC_KEY_ID", "ASC_ISSUER_ID", "ASC_KEY_P8"))


def stop(text):
    print(f"::error::{text}")
    sys.exit(1)


def b64(b):
    return base64.urlsafe_b64encode(b).rstrip(b"=").decode()


def raw(der):
    """OpenSSL's signature is two numbers in DER; a token wants them as 32 bytes each."""
    out, i = b"", 2
    for _ in range(2):
        n = der[i + 1]
        out += der[i + 2:i + 2 + n].lstrip(b"\0").rjust(32, b"\0")
        i += 2 + n
    return out


def token():
    now = int(time.time())
    text = ".".join(b64(json.dumps(p).encode()) for p in (
        {"alg": "ES256", "kid": KEY, "typ": "JWT"}, {"iss": ISSUER, "iat": now, "exp": now + 600, "aud": "appstoreconnect-v1"}))
    with tempfile.NamedTemporaryFile("w", suffix=".p8") as f:
        f.write(P8 + "\n")
        f.flush()
        r = subprocess.run(["openssl", "dgst", "-sha256", "-sign", f.name], input=text.encode(), capture_output=True)
    if r.returncode:
        stop("ASC_KEY_P8 is not a whole .p8 file: paste all of it, with the BEGIN and END lines.")
    return text + "." + b64(raw(r.stdout))


def get(path):
    q = urllib.request.Request("https://api.appstoreconnect.apple.com/v1/" + path, headers={"Authorization": "Bearer " + token()})
    try:
        with urllib.request.urlopen(q, timeout=60) as r:
            return json.load(r)["data"]
    except urllib.error.HTTPError as e:
        if e.code == 401:
            stop("Apple answered 401: the Key ID, the Issuer ID and the .p8 file don't belong together.")
        if e.code == 403:
            stop("Apple answered 403: the key is right but lacks a role, or an agreement waits in App Store Connect.")
        stop(f"Apple answered {e.code}.")


def app():
    found = [a for a in get("apps?limit=50&fields[apps]=bundleId") if a["attributes"]["bundleId"] == APP]
    return found[0]["id"] if found else stop(f"The key works, but it sees no app with the id {APP}.")


def check():
    for n in ("ASC_KEY_ID", "ASC_ISSUER_ID", "ASC_KEY_P8", "DEVELOPMENT_TEAM"):
        v = os.environ.get(n, "")
        if v != v.strip():
            print(f"::notice::{n} has a space or line break around it; it is taken off here.")
    if not re.fullmatch(r"[A-Z0-9]{10}", os.environ.get("DEVELOPMENT_TEAM", "").strip()):
        stop("APPLE_TEAM_ID should be the 10 letters and digits of the membership page.")
    if not re.fullmatch(r"[A-Z0-9]{10}", KEY):
        stop("ASC_KEY_ID should be the 10 letters and digits beside the key's name.")
    if not re.fullmatch(r"[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}", ISSUER):
        stop("ASC_ISSUER_ID should be the long Issuer ID above the list of Team Keys.")
    app()
    # Signing asks for more than reading: 403 here means the key isn't an Admin one.
    get("certificates?limit=1")
    get("profiles?limit=1")
    get("users?limit=1")
    # Apple's record of each App ID holds the team it belongs to.
    team = os.environ.get("DEVELOPMENT_TEAM", "").strip()
    ids = {b["attributes"]["identifier"]: b["attributes"]["seedId"] for b in get("bundleIds?limit=200&fields[bundleIds]=identifier,seedId")}
    for b in (APP, APP + ".widget"):
        if b not in ids:
            stop(f"The team has no App ID {b}.")
        if ids[b] != team:
            stop(f"APPLE_TEAM_ID is not the team that owns {b}.")
    print("Apple accepts the upload key, it sees the app and may sign it.")


def wait(number):
    a = app()
    for _ in range(40):
        for b in get(f"builds?filter[app]={a}&filter[version]={number}&fields[builds]=version,processingState"):
            state = b["attributes"]["processingState"]
            print("Build", number, state, flush=True)
            if state == "VALID":
                return
            if state != "PROCESSING":
                stop(f"Apple could not process build {number}: {state}.")
        time.sleep(30)
    print(f"::warning::Apple is still processing build {number}.")


if __name__ == "__main__":
    check() if sys.argv[1] == "check" else wait(sys.argv[2])
