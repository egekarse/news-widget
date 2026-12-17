"""Turkish text to character ids. Alania's `text_spoken` already spells out numbers, so characters are enough."""

import unicodedata

PAD, SEP = 0, 1
CHARS = " abcçdefgğhıijklmnoöprsştuüvyzwxqâîû.,;:!?'\"-()"
VOCAB = 2 + len(CHARS)
_INDEX = {c: i + 2 for i, c in enumerate(CHARS)}


def normalize(text):
    text = unicodedata.normalize("NFC", text).translate(str.maketrans({"I": "ı", "İ": "i", "’": "'", "“": '"', "”": '"', "–": "-", "—": "-"}))
    return " ".join(text.lower().split())


def encode(text):
    """Characters outside the table are dropped (they are rare in `text_spoken`)."""
    return [_INDEX[c] for c in normalize(text) if c in _INDEX]
