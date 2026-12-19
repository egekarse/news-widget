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
        launch()
        find("Kesit")
        terms = "I am 18 or older and accept the terms of use."
        find(terms)
        screenshot("entry")
        find("Personalised ads", tap=True)
        find("Personalised ad consent details")
        find("Close", tap=True)
        find(terms, tap=True)
        find("Continue without signing in")
        find("Sign in or create an account", tap=True)
        find("Sign in with Google")
        find("Create account")
        screenshot("entry-account")
        find("Back", tap=True)
        find("Next")
        screenshot("welcome")
        find("Sports", tap=True)
        screenshot("topics")
        find("Sports", tap=True)
        find("Next", tap=True)
        find("Which outlets do you follow?")
        screenshot("sources")
        find("Next", tap=True)
        find("How do you like to read?")
        find("Start reading", tap=True)
        find("Skip")
        screenshot("tutorial")
        find("Menu", tap=True)
        find("Topics")
        adb("shell", "input", "keyevent", "BACK")
        find("Tap + to explore countries. Add one if you like.")
        screenshot("country-tour")
        find("Add a country", tap=True)
        find("Cancel", tap=True)
        find("Tap the three dots to see how to follow a topic.")
        find("More")
        screenshot("more-tour")
        find("More", tap=True)
        find("Follow topic", tap=True)
        find("Cancel", tap=True)
        find("Save")
        screenshot("save-tour")
        find("Save", tap=True)
        find("Tap Saved to see your bookmarked stories.")
        screenshot("library-tour")
        find("Saved", tap=True)
        find("Back")
        find("Remove from saved", tap=True)
        find("Feed", tap=True)
        find("Search")
        screenshot("feed")
        # Open the publisher via the card menu and return to the same feed.
        find("More", tap=True)
        find("Follow topic")
        tree = ET.fromstring(adb("exec-out", "cat", "/sdcard/window.xml"))
        menu = next(n.get("text") for n in tree.iter("node") if n.get("text", "").startswith("News from "))
        outlet = menu.removeprefix("News from ")
        find(menu, tap=True)
        find(outlet)
        find("More")
        time.sleep(2)
        screenshot("outlet")
        find("Back", tap=True)
        find("More")
        with subprocess.Popen(["adb", "shell", "input", "swipe", "480", "715", "480", "2000", "1650"]) as swipe:
            time.sleep(1.05)
            screenshot("pull")
            assert swipe.wait(timeout=10) == 0
        screenshot("refresh")
        time.sleep(0.55)
        screenshot("refresh-active")
        find("More")
        time.sleep(4)
        screenshot("after-refresh")
        # Deliver the same intent as a notification without restarting the open activity.
        for i in (1, 2):
            title = "AlertStory" + str(i)
            adb("shell", "am", "start", "-W", "-n", PACKAGE + "/.MainActivity",
                "-a", PACKAGE + ".OPEN_ARTICLE", "-f", "0x34000000",
                "-d", "https://example.org/news/" + str(i), "--es", "title", title, "--ez", "reader", "true")
            find(title)
        screenshot("foreground-alert")
        find("Back", tap=True)
        find("Search", tap=True)
        find("News or outlet", tap=True)
        adb("shell", "input", "text", "sozcu")
        find("Sözcü")
        screenshot("directory")
        find("Sözcü", tap=True)
        find("More")
        screenshot("directory-source")
        find("Back", tap=True)
        find("Clear search", tap=True)
        find("News or outlet", tap=True)
        adb("shell", "input", "text", "test")
        find("Clear search")
        screenshot("search-input")
        adb("shell", "input", "keyevent", "KEYCODE_ENTER")
        find("Clear search")
        screenshot("search-results")
        find("Sort")
        adb("shell", "uiautomator", "dump", "/sdcard/window.xml")
        ui = ET.fromstring(adb("exec-out", "cat", "/sdcard/window.xml"))
        fields = [n for n in ui.iter("node") if n.get("class") == "android.widget.EditText"]
        assert fields, "Search field disappeared"
        assert all(n.get("focused") != "true" for n in fields), "Search kept focus"
        find("Sort", tap=True)
        find("Most relevant")
        find("Newest first")
        screenshot("sort-search")
        find("Newest first", tap=True)
        find("Clear search", tap=True)
        find("News or outlet")
        screenshot("search")
        find("Back", tap=True)
        find("Save", tap=True)
        find("Remove from saved")
        screenshot("bookmark")
        find("More", tap=True)
        find("Follow topic", tap=True)
        find("Name or topic")
        screenshot("follow")
        find("Cancel", tap=True)
        find("Settings", tap=True)
        find("Remove ads")
        screenshot("settings")
        adb("shell", "input", "swipe", "490", "1550", "490", "900", "350")
        find("Account", tap=True)
        find("Sign in with Google")
        screenshot("account")
        find("Create account", tap=True)
        find("Email")
        find("Terms of use")
        find("Data protection notice")
        find("Privacy policy")
        find("Send confirmation link")
        screenshot("account-register")
        adb("shell", "input", "keyevent", "BACK")
        find("Sign in with email", tap=True)
        find("Password")
        screenshot("account-email")
        adb("shell", "input", "keyevent", "BACK")
        find("Sign in with Google")
        adb("shell", "input", "keyevent", "BACK")
        find("Countries and outlets")
        adb("shell", "cmd", "locale", "set-app-locales", PACKAGE, "--user", "0", "--locales", "tr-TR")
        time.sleep(4)
        launch("--ez", "test_summary", "true")
        find("Yapay zekâ özeti  ▼", tap=True)
        time.sleep(7)
        find("Dört iş yerine toplam 204 bin lira ceza kesildi.")
        screenshot("summary-tr")
        adb("shell", "run-as", PACKAGE, "touch", "no_backup/sample-plans")
        launch("--es", "screen", "settings")
        time.sleep(3)
        screenshot("settings-tr")
        find("Dinleme", tap=True)
        find("Duru")
        find("Ekin")
        find("Sistem")
        screenshot("listening-tr")
        find("Duru sesini dinle", tap=True)
        find("Duru örneğini durdur", tap=True)
        find("Ekin sesini dinle", tap=True)
        find("Ekin örneğini durdur", tap=True)
        find("Geri", tap=True)
        find("Bildirimler", tap=True)
        find("Son dakika bildirimleri")
        find("Ayarlar", tap=True)
        find("Ülkeler ve kaynaklar")
        find("Reklamları kaldır", tap=True)
        find("Sadece habere odaklan")
        find("Aylık")
        screenshot("premium-tr")
        find("Yıllık", tap=True)
        find("10 ay fiyatına 12 ay")
        time.sleep(.5)
        screenshot("premium-yearly")
        adb("shell", "input", "swipe", "510", "1710", "510", "840", "500")
        find("Abone ol · Yıllık ₺199,00")
        screenshot("premium-price")
        find("Abonelik koşulları ve ön bilgilendirme", tap=True)
        find("Kapat")
        screenshot("terms-tr")
        find("Kapat", tap=True)
        adb("shell", "input", "swipe", "510", "720", "510", "1800", "500")
        find("Sadece habere odaklan")
        find("Geri", tap=True)
        find("Görünüm", tap=True)
        find("Haber görünümü")
        find("Kesit okuyucusu", tap=True)
        find("Okuyucuda yalnızca metin göster")
        screenshot("reader-settings")
        find("Harici tarayıcı", tap=True)
        screenshot("external-settings")
        find("Uygulama içi tarayıcı", tap=True)
        find("Site reklamlarını engelle")
        screenshot("layout-picker")
        for label, name in [("Kompakt", "compact"), ("Dengeli", "balanced")]:
            find(label, tap=True)
            time.sleep(1)
            find("Akış", tap=True)
            find("Sırala")
            time.sleep(10)
            screenshot("feed-" + name)
            find("Ayarlar", tap=True)
            find("Haber görünümü")
        find("Geri", tap=True)
        adb("shell", "input", "swipe", "490", "1550", "490", "900", "350")
        find("Hakkında", tap=True)
        find("Lisanslar")
        screenshot("about-tr")
        find("Reklam tercihleri", tap=True)
        find("Kişiselleştirilmiş reklamlar")
        screenshot("privacy-tr")
        find("Geri", tap=True)
        find("Lisanslar", tap=True)
        find("yazgı-tts-1 (Erkam Kavak)")
        find("EMA Lightning (Canberk Aslan)")
        screenshot("licenses-tr")
        adb("shell", "input", "keyevent", "BACK")
        find("İlk kurulumu ve turu yeniden aç", tap=True)
        find("Sonraki")
        screenshot("setup-replay")
        adb("shell", "input", "keyevent", "BACK")
        find("Ayarlar", tap=True)
        find("Genel", tap=True)
        for _ in range(3):
            adb("shell", "input", "swipe", "490", "1650", "490", "500", "350")
        find("Kurulumu sıfırla", tap=True)
        find("Sıfırla", tap=True)
        find("Hangi haberleri görmek istersin?")
        screenshot("setup-reset")
        # Reopen midway. An incomplete reset must never drop into the feed.
        launch()
        find("Sonraki")
        adb("shell", "wm", "density", "320")
        adb("shell", "wm", "size", "640x1060")
        adb("shell", "settings", "put", "system", "font_scale", "1.5")
        time.sleep(5)
        for n, label in enumerate(["Sonraki", "Sonraki", "Okumaya başla"]):
            x, y, r, b = find(label, control=True)
            assert b <= 1012 and b-y >= 96 and r <= 640, (x, y, r, b)
            screenshot("compact-setup-" + str(n))
            find(label, tap=True)
        find("Atla")
        screenshot("compact-tour")
        find("Atla", tap=True)
        find("Sırala")
        adb("shell", "cmd", "uimode", "night", "yes")
        time.sleep(4)
        find("Ayarlar", tap=True)
        find("Reklamları kaldır")
        screenshot("compact-settings-dark")
        find("Reklamları kaldır", tap=True)
        find("Sadece habere odaklan")
        screenshot("compact-premium-dark")
    except Exception:
        print(adb("logcat", "-d", "-b", "crash", "-t", "60").decode(errors="replace"))
        print(adb("shell", "dumpsys", "activity", "exit-info", PACKAGE).decode(errors="replace")[:2000])
        screenshot("failure")
        raise
    finally:
        adb("shell", "cmd", "uimode", "night", "no")
        adb("shell", "wm", "size", "reset")
        adb("shell", "wm", "density", "reset")
        adb("shell", "settings", "put", "system", "font_scale", "1.0")
        adb("shell", "run-as", PACKAGE, "rm", "-f", "no_backup/emulator-tests", "no_backup/sample-plans")


if __name__ == "__main__":
    main()
