"""Canonical Turkish text for ASR scoring of prices, dates, codes and units.

The TTS input and the recognizer output often write the same speech
differently: "1.299,90 TL", "1299,90 TL" and "bin iki yüz doksan dokuz lira
doksan kuruş" should all score as the same words. Both sides of every
comparison go through canonical(), so a formatting choice is not counted as a
pronunciation error.
"""

from __future__ import annotations

import re
import unicodedata


ONES = ("", "bir", "iki", "üç", "dört", "beş", "altı", "yedi", "sekiz", "dokuz")
TENS = ("", "on", "yirmi", "otuz", "kırk", "elli", "altmış", "yetmiş", "seksen", "doksan")
SCALES = ((10**12, "trilyon"), (10**9, "milyar"), (10**6, "milyon"), (1000, "bin"))
MONTHS = (
    "ocak", "şubat", "mart", "nisan", "mayıs", "haziran",
    "temmuz", "ağustos", "eylül", "ekim", "kasım", "aralık",
)
ORDINALS = {
    "sıfır": "sıfırıncı", "bir": "birinci", "iki": "ikinci", "üç": "üçüncü",
    "dört": "dördüncü", "beş": "beşinci", "altı": "altıncı", "yedi": "yedinci",
    "sekiz": "sekizinci", "dokuz": "dokuzuncu", "on": "onuncu", "yirmi": "yirminci",
    "otuz": "otuzuncu", "kırk": "kırkıncı", "elli": "ellinci", "altmış": "altmışıncı",
    "yetmiş": "yetmişinci", "seksen": "sekseninci", "doksan": "doksanıncı",
    "yüz": "yüzüncü", "bin": "bininci", "milyon": "milyonuncu",
    "milyar": "milyarıncı", "trilyon": "trilyonuncu",
}
CURRENCIES = {"₺": ("lira", "kuruş"), "TL": ("lira", "kuruş"), "$": ("dolar", "sent"), "€": ("avro", "sent")}
# Equivalent spoken or written forms, applied to whole words after lowercasing.
SYNONYMS = {
    "türk lirası": "lira", "te le": "lira", "tl": "lira", "euro": "avro",
    "kg": "kilogram", "kilo": "kilogram", "gr": "gram", "cm": "santimetre",
    "mm": "milimetre", "ml": "mililitre", "lt": "litre", "km": "kilometre",
    "gb": "gigabayt", "ce be": "gigabayt", "tb": "terabayt", "te be": "terabayt",
    "mah": "miliamper saat", "x": "çarpı", "no": "numara", "vb": "ve benzeri",
    "dr": "doktor",
}

AMOUNT = r"\d{1,3}(?:\.\d{3})+(?:,\d+)?|\d+(?:,\d+)?"
LETTER = r"[^\W\d_]"


def number_words(value: int) -> list[str]:
    if value == 0:
        return ["sıfır"]
    words = []
    for scale, name in SCALES:
        count, value = divmod(value, scale)
        if count:
            # Turkish says "bin", not "bir bin", but "bir milyon".
            if not (scale == 1000 and count == 1):
                words += number_words(count)
            words.append(name)
    hundreds, value = divmod(value, 100)
    if hundreds:
        if hundreds > 1:
            words.append(ONES[hundreds])
        words.append("yüz")
    tens, ones = divmod(value, 10)
    return words + [word for word in (TENS[tens], ONES[ones]) if word]


def digits_words(digits: str) -> str:
    """Read leading zeros aloud, as in phone numbers: 0850 -> sıfır sekiz yüz elli."""
    rest = digits.lstrip("0")
    zeros = ["sıfır"] * (len(digits) - len(rest))
    return " ".join(zeros + (number_words(int(rest)) if rest else []))


def amount_words(amount: str) -> tuple[str, str]:
    whole, _, fraction = amount.replace(".", "").partition(",")
    return digits_words(whole), fraction


def _money(amount: str, currency: str) -> str:
    unit, subunit = CURRENCIES[currency]
    whole, fraction = amount_words(amount)
    cents = int(fraction.ljust(2, "0")[:2]) if fraction else 0
    if not cents:
        return f" {whole} {unit}"
    if whole == "sıfır":
        return f" {digits_words(str(cents))} {subunit}"
    return f" {whole} {unit} {digits_words(str(cents))} {subunit}"


def _date(match: re.Match) -> str:
    day, month, year = (int(part) for part in match.groups())
    if not 1 <= month <= 12:
        return match.group(0)
    return f" {' '.join(number_words(day))} {MONTHS[month - 1]} {' '.join(number_words(year))}"


def _time(match: re.Match) -> str:
    hour, minute = int(match.group(1)), int(match.group(2))
    words = number_words(hour) + (number_words(minute) if minute else [])
    return f" {' '.join(words)}"


def _percent(match: re.Match) -> str:
    whole, fraction = amount_words(match.group(1))
    return f" yüzde {whole}{f' virgül {digits_words(fraction)}' if fraction else ''}"


def _ordinal(match: re.Match) -> str:
    words = digits_words(match.group(1)).split()
    words[-1] = ORDINALS[words[-1]]
    return " ".join(words)


def _decimal(match: re.Match, separator: str) -> str:
    return f" {digits_words(match.group(1))} {separator} {digits_words(match.group(2))}"


def lower_turkish(text: str) -> str:
    return text.translate(str.maketrans({"I": "ı", "İ": "i"})).lower()


def canonical(text: str) -> str:
    """Spell out numbers and symbols, lowercase, and drop punctuation.

    Spelled-out numbers keep no trailing space, so suffixes rejoin them:
    "43'ü" becomes "kırk üçü" and "2026'ya" becomes "iki bin yirmi altıya".
    """
    text = unicodedata.normalize("NFC", text)
    text = re.sub(r"\s", " ", text)  # Includes the no-break space used in app prices.
    text = re.sub(r"\b(\d{1,2})[./](\d{1,2})[./](\d{4})\b", _date, text)
    text = re.sub(r"\b([01]?\d|2[0-3]):([0-5]\d)\b", _time, text)
    text = re.sub(
        rf"([₺$€]) ?({AMOUNT})", lambda m: _money(m.group(2), m.group(1)), text
    )
    text = re.sub(
        rf"({AMOUNT}) ?(TL|₺)(?!{LETTER})", lambda m: _money(m.group(1), m.group(2)), text
    )
    text = re.sub(rf"%\s?({AMOUNT})", _percent, text)
    text = re.sub(r"\b(\d+)\.(?= +[a-zçğıöşü])", _ordinal, text)
    text = re.sub(r"\b\d{1,3}(?:\.\d{3})+\b", lambda m: m.group(0).replace(".", ""), text)
    text = re.sub(r"\b(\d+),(\d+)\b", lambda m: _decimal(m, "virgül"), text)
    text = re.sub(r"\b(\d+)\.(\d+)\b", lambda m: _decimal(m, "nokta"), text)
    text = re.sub(rf"(?<={LETTER})(?=\d)|(?<=\d)(?={LETTER})", " ", text)
    text = re.sub(r"\d+", lambda m: f" {digits_words(m.group(0))}", text)
    text = text.replace("+", " artı ").replace("&", " ve ")

    text = lower_turkish(text)
    text = text.translate(str.maketrans("âîû", "aiu"))
    text = re.sub(r"(?<=\w)['’](?=\w)", "", text)
    text = " ".join("".join(c if c.isalnum() else " " for c in text).split())
    for source in sorted(SYNONYMS, key=len, reverse=True):
        text = re.sub(rf"(?<!\S){re.escape(source)}(?!\S)", SYNONYMS[source], text)
    return text
