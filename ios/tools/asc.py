"""App Store Connect with the upload key, for ios-testflight.yml. Prints what is wrong, never a value.

asc.py check           the three values look right and Apple accepts them (before the long build)
asc.py wait <build>    until Apple has processed this build number
asc.py notes <build>   puts TestFlight's "What to Test" (testflight-notlari.txt) on this build
Needs ASC_KEY_ID, ASC_ISSUER_ID and ASC_KEY_P8. Only notes writes anything; the upload itself is xcodebuild's.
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


def get(path, method="GET", data=None):
    q = urllib.request.Request("https://api.appstoreconnect.apple.com/v1/" + path, method=method,
                               data=json.dumps({"data": data}).encode() if data else None,
                               headers={"Authorization": "Bearer " + token(), "Content-Type": "application/json"})
    # A question is asked again when the line drops; a change is sent once.
    left = 5 if method == "GET" else 0
    try:
        while True:
            try:
                with urllib.request.urlopen(q, timeout=60) as r:
                    return json.load(r)["data"]
            except urllib.error.HTTPError:
                raise
            except OSError as e:
                if not left:
                    raise
                left -= 1
                print("No answer from Apple, asking again:", e, flush=True)
                time.sleep(20)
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


def has(number):
    print("yes" if get(f"builds?filter[app]={app()}&filter[version]={number}&fields[builds]=version") else "no")


def following():
    """The number after the highest one Apple has, so a run that only checked leaves no gap."""
    print(max([0] + [int(b["attributes"]["version"]) for b in get(f"builds?filter[app]={app()}&sort=-uploadedDate&limit=50&fields[builds]=version")]) + 1)


def notes(number):
    text = open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "testflight-notlari.txt"), encoding="utf-8").read().strip()
    a = app()
    build = get(f"builds?filter[app]={a}&filter[version]={number}&fields[builds]=version")[0]["id"]
    have = get(f"builds/{build}/betaBuildLocalizations")
    for l in have:
        get("betaBuildLocalizations/" + l["id"], "PATCH", {"type": "betaBuildLocalizations", "id": l["id"], "attributes": {"whatsNew": text}})
    if not have:
        get("betaBuildLocalizations", "POST", {"type": "betaBuildLocalizations", "attributes": {"locale": "tr", "whatsNew": text},
                                               "relationships": {"build": {"data": {"type": "builds", "id": build}}}})
    print("What to Test is on build", number)
    # Whether the testers get it by themselves; no names, this log is public.
    for g in get(f"betaGroups?filter[app]={a}&fields[betaGroups]=isInternalGroup,hasAccessToAllBuilds"):
        print("Tester group, internal:", g["attributes"].get("isInternalGroup"), "gets every build:", g["attributes"].get("hasAccessToAllBuilds"))


if __name__ == "__main__":
    if sys.argv[1] == "check":
        check()
    elif sys.argv[1] == "next":
        following()
    else:
        {"wait": wait, "has": has, "notes": notes}[sys.argv[1]](sys.argv[2])
