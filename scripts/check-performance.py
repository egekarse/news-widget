"""Compare signed 113 and the candidate on the same disposable API 34 emulator."""
import os
import re
import runpy
import time
import xml.etree.ElementTree as ET

nav = runpy.run_path("scripts/check-navigation.py")
adb, find, screenshot, launch = (nav[name] for name in ("adb", "find", "screenshot", "launch"))
package = nav["PACKAGE"]


def measure(name):
    # Warm images and fonts before measuring. Include both directions.
    run = 0
    for attempt in range(7):
        adb("shell", "dumpsys", "gfxinfo", package, "reset")
        completed = 0
        for y1, y2 in [(1160, 490)] * 4 + [(490, 1160)] * 4:
            adb("shell", "input", "swipe", "270", str(y1), "270", str(y2), "800")
            time.sleep(.5)
            focus = adb("shell", "dumpsys", "activity", "activities")
            if any(b"mResumedActivity" in line and b".BrowserActivity" in line for line in focus.splitlines()):
                break
            completed += 1
        raw = adb("shell", "dumpsys", "gfxinfo", package).decode()
        adb("shell", "uiautomator", "dump", "/sdcard/round.xml")
        ui = ET.fromstring(adb("exec-out", "cat", "/sdcard/round.xml"))
        if completed < 8 or not any(n.get("content-desc") == "More" or n.get("text") == "More" for n in ui.iter("node")):
            print("Discarding off-feed sample", name, attempt, flush=True)
            screenshot(f"{name}-discarded-{attempt}")
            launch()
            find("More")
            time.sleep(6)
            continue
        stats = [line.strip() for line in raw.splitlines()
                 if re.match(r"(Total frames rendered|Janky frames:|\d+th percentile:)", line.strip())]
        assert stats and "Total frames rendered: 0" not in stats, "No frames"
        print("SCROLL", name, run, *stats, flush=True)
        screenshot(f"{name}-{run}")
        run += 1
        if run == 4:
            return
    raise RuntimeError("Too few verified feed samples")


def install_and_measure(apk, name):
    adb("install", apk)
    adb("shell", "pm", "grant", package, "android.permission.POST_NOTIFICATIONS")
    adb("shell", "dumpsys", "deviceidle", "whitelist", "+" + package)
    launch()
    find("I am 18 or older and accept the terms of use.", tap=True)
    find("Continue without signing in", tap=True)
    find("Next", tap=True)
    find("Which outlets do you follow?")
    find("Next", tap=True)
    find("Start reading", tap=True)
    find("Skip", tap=True)
    find("More")
    time.sleep(20)
    screenshot(name + "-start")
    measure(name)
    find("Settings", tap=True)
    label = "Notifications" if name == "candidate" else "Ad-free Kesit"
    find(label)
    screenshot(name + "-settings")
    find(label, tap=True)
    find("Breaking news alerts" if name == "candidate" else "Focus on the story")
    screenshot(name + "-details")


if __name__ == "__main__":
    assert os.getenv("GITHUB_ACTIONS") == "true"
    assert adb("shell", "getprop", "ro.kernel.qemu").strip() == b"1"
    assert package.encode() not in adb("shell", "pm", "list", "packages")
    nav["SHOTS"].mkdir(exist_ok=True)
    time.sleep(90)
    adb("shell", "wm", "size", "720x1560")
    adb("shell", "wm", "density", "280")
    time.sleep(5)
    adb("shell", "settings", "put", "global", "heads_up_notifications_enabled", "0")
    try:
        install_and_measure("baseline.apk", "baseline")
        adb("uninstall", package)
        install_and_measure("Kesit.apk", "candidate")
    except Exception:
        screenshot("failure")
        print(adb("logcat", "-d", "-b", "crash", "-t", "45").decode(errors="replace"))
        raise
