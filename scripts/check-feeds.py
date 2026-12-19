"""Report publisher availability and age without gating releases on third-party outages."""
import concurrent.futures
import datetime as dt
import email.utils
import re
import urllib.request
import xml.etree.ElementTree as ET
from collections import Counter
from pathlib import Path


def published(value):
    try:
        instant = dt.datetime.fromisoformat(value.replace("Z", "+00:00"))
    except ValueError:
        try:
            instant = email.utils.parsedate_to_datetime(value)
        except (ValueError, TypeError, OverflowError):
            return None
    return instant if instant.tzinfo else instant.replace(tzinfo=dt.timezone.utc)


def inspect_feed(url):
    request = urllib.request.Request(url, headers={"User-Agent": "Mozilla/5.0 (Linux; Android) Pulse"})
    try:
        with urllib.request.urlopen(request, timeout=15) as response:
            payload = response.read(6_000_000).strip()
        # Match the narrow fixes in normalizeFeedXml before checking the feed.
        media = b'xmlns:media="http://search.yahoo.com/mrss/"'
        if media + b" " + media in payload[:1024]:
            payload = payload.replace(media + b" " + media, media, 1)
        elif b"Fast Company T&uuml;rkiye" in payload[:1024]:
            payload = payload.replace(b"&uuml;", "ü".encode()).replace(b"&nbsp;", b" ")
        doc = ET.fromstring(payload)
        items = doc.findall(".//{*}item") or doc.findall(".//{*}entry")
        dates = []
        count = 0
        for item in items:
            if not (item.findtext("{*}title") or "").strip():
                continue
            if not any((link.text or link.get("href", "")).strip().startswith(("https://", "http://"))
                       for link in item.findall("{*}link") if link.get("rel", "alternate") == "alternate"):
                continue
            count += 1
            for key in ("pubDate", "date", "published", "updated"):
                value = item.findtext("{*}" + key)
                date = published(value.strip()) if value else None
                if date:
                    dates.append(date)
                    break
        if not count:
            return "FAIL", "no linked stories"
        if not dates:
            return "UNDATED", str(count)
        age = dt.datetime.now(dt.timezone.utc) - max(dates)
        status = "STALE" if age.days > 14 else "OK"
        return status, f"{count} latest={max(dates).date()}"
    except Exception as exc:
        return "FAIL", type(exc).__name__


if __name__ == "__main__":
    catalog = Path("app/src/main/java/com/ege/newswidget/Publishers.kt").read_text()
    urls = sorted(set(re.findall(r'Publisher\("[^"]+", "(https://[^"]+)"', catalog)))
    if not urls:
        raise ValueError("Empty publisher catalog")
    totals = Counter()
    with concurrent.futures.ThreadPoolExecutor(max_workers=6) as pool:
        for url, (status, details) in zip(urls, pool.map(inspect_feed, urls)):
            print("FEED", status, details, url, flush=True)
            totals[status] += 1
    print("Checked", len(urls), "distinct feeds", dict(totals))
