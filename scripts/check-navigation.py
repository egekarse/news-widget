"""Smoke test on the clean English API 34 emulator used by the preview job."""
import re
import subprocess
import time
import xml.etree.ElementTree as ET
from pathlib import Path

PACKAGE = "com.ege.newswidget"
SHOTS = Path("shots")


def adb(*args):
    return subprocess.check_output(["adb", *args], timeout=40)


def screenshot(name):
    png = adb("exec-out", "screencap", "-p")
    if not png.startswith(b"\x89PNG"):
        raise RuntimeError("Screenshot failed")
    (SHOTS / f"{name}.png").write_bytes(png)


def find(label, tap=False, control=False):
    deadline = time.monotonic() + 60
    while time.monotonic() < deadline:
        time.sleep(1)
        try:
            adb("shell", "uiautomator", "dump", "/sdcard/window.xml")
            root = ET.fromstring(adb("exec-out", "cat", "/sdcard/window.xml"))
        except (ET.ParseError, subprocess.CalledProcessError):
            continue
        # Only dismiss an emulator launcher ANR, never a Kesit error.
        if any("Pixel Launcher isn" in n.get("text", "") for n in root.iter("node")):
            for node in root.iter("node"):
                if node.get("resource-id") == "android:id/aerr_close":
                    x, y, r, b = map(int, re.findall(r"\d+", node.get("bounds")))
                    adb("shell", "input", "tap", str((x+r)//2), str((y+b)//2))
                    break
            continue
        for node in root.iter("node"):
            if node.get("package") != PACKAGE:
                continue
            if label not in (node.get("text"), node.get("content-desc")):
                continue
            if control:
                parents = {child: parent for parent in root.iter() for child in parent}
                while node.get("clickable") != "true" and node in parents:
                    node = parents[node]
                assert node.get("clickable") == "true", label
                print("Touch area", label, node.get("bounds"), flush=True)
            print("Found", label, flush=True)
            if tap:
                x, y, r, b = map(int, re.findall(r"\d+", node.get("bounds")))
                adb("shell", "input", "tap", str((x+r)//2), str((y+b)//2))
            return tuple(map(int, re.findall(r"\d+", node.get("bounds"))))
    raise RuntimeError(f"Missing UI element: {label}")


def launch(*extras):
    adb("shell", "am", "force-stop", PACKAGE)
    adb("shell", "am", "start", "-W", "-n", PACKAGE + "/.MainActivity", *extras)


def main():
    SHOTS.mkdir(exist_ok=True)
    adb("install", "-r", "Kesit.apk")
    # The fresh Google APIs image restarts FontsProvider during provisioning.
    # Let it settle before opening a UI that depends on Play Services.
    time.sleep(90)
    # A heads-up alert can intercept the clear button during the search test.
    adb("shell", "settings", "put", "global", "heads_up_notifications_enabled", "0")
    adb("shell", "dumpsys", "deviceidle", "whitelist", "+" + PACKAGE)
    adb("shell", "pm", "grant", PACKAGE, "android.permission.POST_NOTIFICATIONS")
    adb("shell", "run-as", PACKAGE, "mkdir", "-p", "no_backup")
    adb("shell", "run-as", PACKAGE, "touch", "no_backup/emulator-tests")
    try:
        adb("shell", "run-as", PACKAGE, "touch", "no_backup/smoke-gate")
        launch("--ez", "skip_welcome", "true")
        time.sleep(6)
        launch()
        find("A new Kesit is ready")
        find("Install")
        screenshot("update-dialog")
        find("Later",tap=True)
        time.sleep(2)
        launch()
        find("Settings",tap=True)
        find("Install")
        screenshot("update-settings")
        find("Install",tap=True)
        time.sleep(2)
        screenshot("install-started")
    except Exception:
        print(adb("logcat", "-d", "-b", "crash", "-t", "60").decode(errors="replace"))
        print(adb("shell", "dumpsys", "activity", "exit-info", PACKAGE).decode(errors="replace")[:2000])
        screenshot("failure")
        raise
    finally:
        adb("shell", "wm", "size", "reset")
        adb("shell", "wm", "density", "reset")
        adb("shell", "settings", "put", "system", "font_scale", "1.0")
        adb("shell", "run-as", PACKAGE, "rm", "-f", "no_backup/emulator-tests")


if __name__ == "__main__":
    main()

