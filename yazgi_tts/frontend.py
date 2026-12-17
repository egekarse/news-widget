"""Written Turkish -> the spoken form the TTS was trained on (Alania `text_spoken` style), and sentence chunks.

normalizer-tr (pinned 0.7.0, Apache-2.0) reads numbers, money, dates, times, percentages and phone numbers with correct
suffix harmony. It runs in its "preserve" policy, so it never reads symbols aloud ("eğik çizgi", "aç parantez");
the rules here cover what it leaves unresolved: ordinals, slash dates, ranges, more units, initialisms spelled with
Turkish letter names ("KVKK" -> "ke ve ke ke", as in Alania), clothing sizes, and any digits still left (read as
numbers, so text.py never drops them). There is no word list beyond the Turkish readings below; callers can pass
their own `pronunciations` for names the rules read wrongly.
"""

import re

from .turkish_text import MONTHS, ORDINALS, digits_words, number_words

LETTERS = {"A": "a", "B": "be", "C": "ce", "Ç": "çe", "D": "de", "E": "e", "F": "fe", "G": "ge", "Ğ": "yumuşak ge",
           "H": "he", "I": "ı", "İ": "i", "J": "je", "K": "ke", "L": "le", "M": "me", "N": "ne", "O": "o", "Ö": "ö",
           "P": "pe", "Q": "ku", "R": "re", "S": "se", "Ş": "şe", "T": "te", "U": "u", "Ü": "ü", "V": "ve", "W": "çift ve",
           "X": "iks", "Y": "ye", "Z": "ze"}
# Acronyms that Turkish speakers say as a word, not letter by letter. Every other all-caps word is spelled with
# Turkish letter names.
READ_AS_WORDS = {"NATO": "nato", "NASA": "nasa", "UNICEF": "yunisef", "UEFA": "uefa", "FIFA": "fifa", "IBAN": "iban",
                 "PIN": "pin", "OK": "okey", "LED": "led", "RAM": "ram", "COVID": "kovid", "ODTÜ": "odtü",
                 "TÜBİTAK": "tübitak", "WiFi": "vayfay", "Wi-Fi": "vayfay"}
SIZES = {"XS": "iks es", "S": "es", "M": "em", "L": "el", "XL": "iks el", "XXL": "dabıl iks el", "XXXL": "tripıl iks el"}
UNITS = {"GB": "gigabayt", "MB": "megabayt", "TB": "terabayt", "KB": "kilobayt", "mAh": "miliamper saat", "sn": "saniye",
         "dk": "dakika", "Hz": "hertz", "W": "vat", "V": "volt", "mm": "milimetre", "lt": "litre"}
UPPER = "A-ZÇĞİÖŞÜ"
LOWER = "a-zçğıöşüâîû"


def spell(word):
    return " ".join(LETTERS.get(c, c.lower()) for c in word if c.isalpha())


def _number(digits):
    return digits_words(digits) if digits.startswith("0") and len(digits) > 1 else " ".join(number_words(int(digits)))


def _ordinal(match):
    words = number_words(int(match.group(1)))
    return " ".join(words[:-1] + [ORDINALS.get(words[-1], words[-1])])


def _date(match):
    day, month, year = (int(g) for g in match.groups())
    if not (1 <= day <= 31 and 1 <= month <= 12):
        return match.group(0)
    return f"{' '.join(number_words(day))} {MONTHS[month - 1].capitalize()} {' '.join(number_words(year))}"


def _time(match):
    hour, minute, suffix = int(match.group(1)), int(match.group(2)), match.group(3) or ""
    words = number_words(hour) + (number_words(minute) if minute else [])
    return " ".join(words) + suffix[1:]


def _digit_groups(match):
    """Long digit strings are codes or phone numbers: read in groups, not as millions."""
    d = match.group(0)
    if d.startswith("0") and len(d) == 11:
        sizes = (4, 3, 2, 2)
    elif d.startswith("5") and len(d) == 10:
        sizes = (3, 3, 2, 2)
    else:
        sizes = (3,) * (len(d) // 3) + ((len(d) % 3,) if len(d) % 3 else ())
    out, i = [], 0
    for n in sizes:
        out.append(d[i:i + n]); i += n
    return " ".join(out)


def _with_suffix(spoken, suffix):
    """Attach an apostrophe suffix as written ("KDV'si" -> "ke de vesi")."""
    return spoken + suffix if suffix else spoken


def _token(match):
    word, suffix = match.group(1), (match.group(2) or "")[1:]
    return _with_suffix(READ_AS_WORDS.get(word) or spell(word), suffix)


def before(text, pronunciations=None):
    """Rules applied to the written text before normalizer-tr; `pronunciations` ({"Xiaomi": "şaomi"}) go first."""
    for name in sorted(pronunciations or {}, key=len, reverse=True):
        text = re.sub(rf"(?<![\w']){re.escape(name)}(?=$|[^\w])", pronunciations[name], text)
    text = re.sub(r"\b(\d{1,2})[./](\d{1,2})[./](\d{4})\b", _date, text)
    text = re.sub(r"\b(\d{1,2}):(\d{2}):(\d{2})\b", lambda m: " ".join(_number(g) for g in m.groups()), text)
    text = re.sub(r"\b([01]?\d|2[0-3]):([0-5]\d)\b(?!:)('[a-zçğıöşü]+)?", _time, text)
    text = re.sub(r"₺\s?(\d[\d.,]*)", r"\1 TL", text)
    text = re.sub(r"\b\d{1,3}(?:\.\d{3})+\b(?!\.\d)", lambda m: m.group(0).replace(".", ""), text)
    text = re.sub(r"\b(\d+)\.(\d+)\b", r"\1 nokta \2", text)                       # versions: HDMI 2.1
    text = re.sub(r"(?<![\d ])\d{7,}(?!\d)|(?<=\s)\d{7,}(?!\d)", _digit_groups, text)
    text = re.sub(r"\b([A-Za-z])(\d+)\b", lambda m: f"{LETTERS.get(m.group(1).translate(str.maketrans('iı', 'İI')).upper(), m.group(1))} {m.group(2)}", text)
    text = re.sub(rf"\b(\d+)\.(?=\s+[{LOWER}])", _ordinal, text)
    text = re.sub(r"(?<![\d:.,-])(\d+)\s*[-–]\s*(\d+)(?![\d:-]|[.,]\d)", r"\1 ila \2", text)  # not phones, dates, times
    text = re.sub(rf"(?<![\w])(?:{'|'.join(sorted(SIZES, key=len, reverse=True))})(?=[,.;\s]|$)",
                  lambda m: SIZES[m.group(0)], text) if re.search(r"\b(beden|boy)\w*", text, re.I) else text
    text = re.sub(rf"(?<=\d)\s*({'|'.join(UNITS)})/({'|'.join(UNITS)})\b", lambda m: f" {UNITS[m.group(1)]} bölü {UNITS[m.group(2)]}", text)
    text = re.sub(rf"(?<=\d)\s*({'|'.join(UNITS)})(?:'([a-zçğıöşü]+))?\b", lambda m: f" {UNITS[m.group(1)]}{m.group(2) or ''}", text)
    return text


def after(text):
    """Rules applied to normalizer-tr's output: initialisms, then any digits it could not read."""
    text = re.sub(rf"(?<![\w])((?:Wi-Fi|WiFi)|[{UPPER}][{UPPER}0-9]*[{UPPER}])('[{LOWER}]+)?(?![\w])", _token, text)
    text = re.sub(r"(\d+)(?:'([a-zçğıöşü]+))?", lambda m: _number(m.group(1)) + (m.group(2) or ""), text)
    text = text.replace("/", " ").replace("&", " ve ").replace("+", " artı ")
    return " ".join(text.split())


_NORMALIZER = None


def normalize(text, pronunciations=None):
    global _NORMALIZER
    if not text.strip():
        return ""                                       # normalizer-tr rejects empty input
    if _NORMALIZER is None:
        from normalizer_tr import Normalizer           # pip normalizer-tr==0.7.0
        _NORMALIZER = Normalizer()
    return after(_NORMALIZER.normalize(before(text, pronunciations), ambiguity_policy="preserve").normalized_text)


def sentences(text, max_chars=300):
    """Split into sentences, and split sentences longer than `max_chars` at commas/semicolons, so every chunk stays
    within the clip lengths the model was trained on (up to 20 s, ~400 characters)."""
    parts = [p for p in re.split(r"(?<=[.!?…])\s+", text.strip()) if p]
    chunks = []
    for part in parts:
        while len(part) > max_chars:
            cuts = [m.end() for m in re.finditer(r"[,;:]\s", part) if m.end() <= max_chars]
            cut = cuts[-1] if cuts else (part.rfind(" ", 0, max_chars) + 1 or max_chars)
            chunks.append(part[:cut].strip()); part = part[cut:]
        if part.strip():
            chunks.append(part.strip())
    return chunks


def chunks(text, max_chars=300):
    """Whole sentences packed into chunks of at most `max_chars` (~18 s; reading stays clean up to ~340, the training length), so a paragraph is read in as few passes as
    possible; only a sentence longer than that is cut at a comma or semicolon (see `sentences`)."""
    out = []
    for sentence in sentences(text, max_chars):
        if out and len(out[-1]) + 1 + len(sentence) <= max_chars:
            out[-1] += " " + sentence
        else:
            out.append(sentence)
    return out
