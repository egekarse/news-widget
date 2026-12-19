"""Compare signed 113 and the candidate on the same disposable API 34 emulator."""
import os
import re
import runpy
import time

nav = runpy.run_path("scripts/check-navigation.py")
adb, find, screenshot, launch = (nav[name] for name in ("adb", "find", "screenshot", "launch"))
package = nav["PACKAGE"]


def measure(name):
    # Warm images and fonts before measuring. Include both directions.
    for run in range(4):
        adb("shell", "dumpsys", "gfxinfo", package, "reset")
        for y1, y2 in [(1770, 750)] * 4 + [(750, 1770)] * 4:
            adb("shell", "input", "swipe", "410", str(y1), "410", str(y2), "530")
            time.sleep(.35)
        raw = adb("shell", "dumpsys", "gfxinfo", package).decode()
        stats = [line.strip() for line in raw.splitlines()
                 if re.match(r"(Total frames rendered|Janky frames:|\d+th percentile:)", line.strip())]
        assert stats and "Total frames rendered: 0" not in stats, "No frames"
        print("SCROLL", name, run, *stats, flush=True)
        screenshot(f"{name}-{run}")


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
    time.sleep(14)
    screenshot(name + "-start")
    measure(name)
    find("Settings", tap=True)
    label = "Remove ads" if name == "candidate" else "Ad-free Kesit"
    find(label)
    screenshot(name + "-settings")
    find(label, tap=True)
    find("Focus on the story")
    screenshot(name + "-plans")


if __name__ == "__main__":
    assert os.getenv("GITHUB_ACTIONS") == "true"
    assert adb("shell", "getprop", "ro.kernel.qemu").strip() == b"1"
    assert package.encode() not in adb("shell", "pm", "list", "packages")
    nav["SHOTS"].mkdir(exist_ok=True)
    time.sleep(90)
    adb("shell", "settings", "put", "global", "heads_up_notifications_enabled", "0")
    try:
        install_and_measure("baseline.apk", "baseline")
        adb("uninstall", package)
        install_and_measure("Kesit.apk", "candidate")
    except Exception:
        screenshot("failure")
        print(adb("logcat", "-d", "-b", "crash", "-t", "45").decode(errors="replace"))
        raise
