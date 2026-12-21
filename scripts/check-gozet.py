"""Offline API 34 smoke, using synthetic articles and disposable emulator data only."""
import importlib.util
import re
import time
from pathlib import Path

spec = importlib.util.spec_from_file_location("navigation", Path(__file__).with_name("check-navigation.py"))
ui = importlib.util.module_from_spec(spec)
spec.loader.exec_module(ui)
adb, find, launch, shot, package = ui.adb, ui.find, ui.launch, ui.screenshot, ui.PACKAGE
age = "I am 18 or older."
terms = "I have read and accept the terms of use."
sign = "Sign in or create an account"
guest = "Continue without signing in"


def prepare():
    adb("shell", "pm", "grant", package, "android.permission.POST_NOTIFICATIONS")
    adb("shell", "run-as", package, "mkdir", "-p", "no_backup")
    adb("shell", "run-as", package, "touch", "no_backup/emulator-tests")


def legal():
    return adb("exec-out", "run-as", package, "cat", "shared_prefs/legal.xml").decode()


def next_to(label, enabled):
    find(label, control=True)
    root = ui.ET.fromstring(adb("exec-out", "cat", "/sdcard/window.xml"))
    parents = {child: parent for parent in root.iter() for child in parent}
    n = next(n for n in root.iter("node") if n.get("text") == label)
    while n.get("clickable") != "true" and n in parents:
        n = parents[n]
    assert n.get("enabled") == str(enabled).lower(), (label, n.attrib)


def upgrade():
    adb("install", "-r", "baseline.apk")
    prepare()
    launch()
    find("I am 18 or older and accept the terms of use.", tap=True)
    find(guest, tap=True)
    find("Next")
    old = re.search(r'preview_v3_id">([^<]+)', legal()).group(1)
    launch("--ez", "skip_welcome", "true", "--ei", "test_feed_density", "2")
    find("Saved")
    launch("--ez", "test_summary", "true")
    find("Save", tap=True)
    find("Remove from saved")
    shot("old-saved")
    time.sleep(2)
    adb("install", "-r", "candidate.apk")
    launch()
    find("Data protection notice")
    shot("updated-notice")
    next_to(guest, False)
    find(terms, tap=True)
    next_to(guest, False)
    find(age, tap=True)
    find(guest, tap=True)
    find("Saved", tap=True)
    find("İstanbul’da asayiş denetimi")
    shot("updated-saved")
    assert re.search(r'preview_v3_id">([^<]+)', legal()).group(1) != old
    assert "preview_v3_offered_at" in legal()
    print("Upgrade renewed terms acceptance and retained onboarding and saved story", flush=True)


def hidden_source():
    find("More", tap=True)
    find("Hide Örnek", tap=True)
    find("Source hidden. You can undo this in Settings.", tap=True)
    find("Countries and outlets")
    find("Hidden sources")
    shot("hidden-source")
    find("+ Örnek", tap=True)
    find("Countries and outlets")
    assert "Hidden sources" not in adb("exec-out", "cat", "/sdcard/window.xml").decode()
    print("Hidden source shortcut and restore passed", flush=True)


def verify_google():
    find("Continue with Google")
    tree = adb("exec-out", "cat", "/sdcard/window.xml").decode()
    root = ui.ET.fromstring(tree)
    assert any(n.get("clickable") == "true" and n.get("enabled") == "true" and
               any(c.get("text") == "Continue with Google" for c in n.iter("node"))
               for n in root.iter("node"))
    assert terms not in tree and age not in tree and guest not in tree


def fresh():
    adb("shell", "pm", "clear", package)
    prepare()
    adb("shell", "cmd", "uimode", "night", "no")
    launch()
    find("Gözet")
    next_to(sign, False)
    shot("light")
    for name, title in [("terms", "Terms of use"), ("notice", "Data protection notice"), ("privacy", "Privacy policy")]:
        find(title, tap=True)
        find("Close")
        time.sleep(1)
        shot(name)
        find("Close", tap=True)
    adb("shell", "cmd", "uimode", "night", "yes")
    time.sleep(3)
    find(age)
    shot("dark")
    find(terms, tap=True)
    next_to(guest, False)
    find(age, tap=True)
    next_to(sign, True)
    find(sign, tap=True)
    find("Create account")
    shot("methods")
    find("Sign in with Google", tap=True)
    verify_google()
    shot("google-login")
    adb("shell", "input", "keyevent", "BACK")
    find("Create account", tap=True)
    find("Send confirmation link")
    shot("register")
    find("Sign in with Google", tap=True)
    verify_google()
    shot("google-register")
    adb("shell", "input", "keyevent", "BACK")
    find("Send confirmation link")
    adb("shell", "input", "keyevent", "BACK")
    find("Sign in with email", tap=True)
    find("Password")
    shot("email")
    adb("shell", "input", "keyevent", "BACK")
    find(guest, tap=True)
    find("Next")
    shot("guest")
    assert all("preview_v3_" + tag in legal() for tag in ("adult_at", "time", "notice", "privacy", "offered_at"))
    print("Fresh gate, documents, login methods, registration UI and guest passed", flush=True)


def countries():
    find("Next", tap=True)
    find("Which outlets do you follow?")
    find("Next", tap=True)
    find("Start reading", tap=True)
    find("Skip", tap=True)
    find("Saved")
    # Stay in the first session to verify no battery prompt covers the tutorial.
    find("Add a country", tap=True)
    find("Spain", tap=True)
    find("Save", tap=True)
    find("Spain")
    find("Add a country", tap=True)
    find("Spain")
    shot("countries")
    find("Spain", tap=True)
    find("Save", tap=True)
    time.sleep(2)
    find("Add a country")
    assert 'text="Spain"' not in adb("exec-out", "cat", "/sdcard/window.xml").decode()
    print("Country add and remove passed", flush=True)


def summary():
    launch("--ez", "test_summary", "true", "--ez", "skip_welcome", "true")
    find("AI summary  ▼", tap=True)
    find("Original article language", tap=True)
    find("Türkçe", tap=True)
    find("Türkçe")
    shot("summary-language")
    find("Show summary", tap=True)
    find("AI summary  ▲")
    time.sleep(2)
    launch("--ez", "test_summary", "true", "--ez", "skip_welcome", "true")
    find("AI summary  ▼", tap=True)
    find("AI summary  ▲")
    print("Summary picker and persisted choice passed", flush=True)


def digest():
    prepare()
    adb("shell", "cmd", "locale", "set-app-locales", package, "--user", "0", "--locales", "tr-TR")
    time.sleep(3)
    launch("--ez", "sample_digest", "true", "--ez", "skip_welcome", "true")
    time.sleep(5)
    adb("shell", "cmd", "statusbar", "expand-notifications")
    time.sleep(2)
    shot("digest")
    assert "Günün Özeti" in adb("shell", "dumpsys", "notification", "--noredact").decode(errors="ignore")
    adb("shell", "cmd", "statusbar", "collapse")


def widget():
    prepare()
    adb("shell", "cmd", "statusbar", "collapse")
    launch("--ez", "pin_widget", "true")
    time.sleep(5)
    shot("pin")
    adb("shell", "uiautomator", "dump", "/sdcard/pin.xml")
    tree = adb("exec-out", "cat", "/sdcard/pin.xml").decode()
    for n in ui.ET.fromstring(tree).iter("node"):
        if n.get("text", "").lower() in ("add", "add automatically", "add to home screen"):
            x, y, r, b = map(int, re.findall(r"\d+", n.get("bounds")))
            adb("shell", "input", "tap", str((x+r)//2), str((y+b)//2))
            break
    else:
        raise RuntimeError("Widget pin button unavailable")
    time.sleep(6)
    shot("widget")
    adb("shell", "input", "keyevent", "HOME")
    time.sleep(4)
    shot("home")
    assert "couldn't add widget" not in tree.lower()
    print("Widget pin accepted, check home screenshot for rendering", flush=True)


def turkish():
    adb("shell", "pm", "clear", package)
    adb("shell", "cmd", "locale", "set-app-locales", package, "--user", "0", "--locales", "tr-TR")
    adb("shell", "am", "start", "-n", package + "/.MainActivity")
    time.sleep(0.35)
    shot("splash")
    find("18 yaşımı doldurdum.")
    shot("dark-tr")
    adb("shell", "cmd", "uimode", "night", "no")
    time.sleep(3)
    find("Kullanım koşullarını okudum ve kabul ediyorum.")
    shot("light-tr")


ui.SHOTS.mkdir(exist_ok=True)
time.sleep(65)
adb("shell", "cmd", "connectivity", "airplane-mode", "enable")
adb("shell", "svc", "wifi", "disable")
adb("shell", "settings", "put", "global", "heads_up_notifications_enabled", "0")
adb("shell", "dumpsys", "deviceidle", "whitelist", "+" + package)
adb("logcat", "-c")
failures = []
for check in (upgrade, hidden_source, fresh, countries, summary, digest, widget, turkish):
    try:
        if check == fresh:
            adb("install", "-r", "candidate.apk")
        check()
    except Exception as err:
        shot("failure-" + check.__name__)
        failures.append(check.__name__)
        print(check.__name__, repr(err), flush=True)
crash = adb("logcat", "-d", "-b", "crash").decode(errors="ignore")
if package in crash:
    print(crash[-2500:])
    failures.append("crash")
assert not failures, failures
