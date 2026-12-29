"""Number words and normalisation for English and Kannada."""
from __future__ import annotations

import re

KN_DIGITS = "೦೧೨೩೪೫೬೭೮೯"

EN_UNITS = {
    "zero": 0, "one": 1, "two": 2, "three": 3, "four": 4, "five": 5, "six": 6,
    "seven": 7, "eight": 8, "nine": 9, "ten": 10, "eleven": 11, "twelve": 12,
    "thirteen": 13, "fourteen": 14, "fifteen": 15, "sixteen": 16,
    "seventeen": 17, "eighteen": 18, "nineteen": 19,
}
EN_TENS = {"twenty": 20, "thirty": 30, "forty": 40, "fifty": 50, "sixty": 60,
           "seventy": 70, "eighty": 80, "ninety": 90}
# Speech engines often return homophones for small numbers.
EN_HOMOPHONES = {"won": 1, "to": 2, "too": 2, "tu": 2, "for": 4, "fore": 4}

# Kannada number-word stems (case suffixes like -ಕ್ಕೆ, -ರಿಂದ attach to the stem).
KN_STEMS: list[tuple[str, int]] = sorted(
    [
        ("ಸೊನ್ನೆ", 0), ("ಒಂದ", 1), ("ಒಂದು", 1), ("ಎರಡ", 2), ("ಮೂರ", 3),
        ("ನಾಲ್ಕ", 4), ("ನಾಲ್", 4), ("ಐದ", 5), ("ಆರ", 6), ("ಏಳ", 7), ("ಎಂಟ", 8),
        ("ಒಂಬತ್ತ", 9), ("ಒಂಭತ್ತ", 9), ("ಹತ್ತ", 10), ("ಹನ್ನೊಂದ", 11),
        ("ಹನ್ನೆರಡ", 12), ("ಹದಿಮೂರ", 13), ("ಹದಿನಾಲ್ಕ", 14), ("ಹದಿನೈದ", 15),
        ("ಹದಿನಾರ", 16), ("ಹದಿನೇಳ", 17), ("ಹದಿನೆಂಟ", 18), ("ಹತ್ತೊಂಬತ್ತ", 19),
        ("ಇಪ್ಪತ್ತ", 20), ("ಮೂವತ್ತ", 30), ("ನಲವತ್ತ", 40), ("ಐವತ್ತ", 50),
        ("ಅರವತ್ತ", 60), ("ಎಪ್ಪತ್ತ", 70), ("ಎಂಬತ್ತ", 80), ("ತೊಂಬತ್ತ", 90),
        ("ನೂರ", 100),
    ],
    key=lambda p: -len(p[0]),
)

# Spoken forms for answers (0-20 and tens); other numbers are read as digits.
KN_SPOKEN = {
    0: "ಸೊನ್ನೆ", 1: "ಒಂದು", 2: "ಎರಡು", 3: "ಮೂರು", 4: "ನಾಲ್ಕು", 5: "ಐದು",
    6: "ಆರು", 7: "ಏಳು", 8: "ಎಂಟು", 9: "ಒಂಬತ್ತು", 10: "ಹತ್ತು", 11: "ಹನ್ನೊಂದು",
    12: "ಹನ್ನೆರಡು", 13: "ಹದಿಮೂರು", 14: "ಹದಿನಾಲ್ಕು", 15: "ಹದಿನೈದು",
    16: "ಹದಿನಾರು", 17: "ಹದಿನೇಳು", 18: "ಹದಿನೆಂಟು", 19: "ಹತ್ತೊಂಬತ್ತು",
    20: "ಇಪ್ಪತ್ತು", 30: "ಮೂವತ್ತು", 40: "ನಲವತ್ತು", 50: "ಐವತ್ತು", 60: "ಅರವತ್ತು",
    70: "ಎಪ್ಪತ್ತು", 80: "ಎಂಬತ್ತು", 90: "ತೊಂಬತ್ತು", 100: "ನೂರು",
}
EN_SPOKEN = {v: k for k, v in EN_UNITS.items()}
EN_SPOKEN.update({v: k for k, v in EN_TENS.items()})
EN_SPOKEN[100] = "one hundred"


def say(n: int, lang: str) -> str:
    table = KN_SPOKEN if lang == "kn" else EN_SPOKEN
    return table.get(n, str(n))


def to_ascii_digits(text: str) -> str:
    return "".join(str(KN_DIGITS.index(c)) if c in KN_DIGITS else c for c in text)


TOKEN_RE = re.compile(r"\d+|[+\-*/×÷]|[A-Za-z']+|[\u0C80-\u0CFF]+")


_FUSE_WORDS = ("plus", "minus", "times", "hundred")


def _split_fused(t: str) -> list[str]:
    """Speech engines sometimes glue words together ("oneplus" for "one plus").

    Split a token into known number/operator words when that is the only sensible reading;
    otherwise leave it alone.
    """
    vocab = set(EN_UNITS) | set(EN_TENS) | set(_FUSE_WORDS)
    if not t.isascii() or not t.isalpha() or t in vocab or t in EN_HOMOPHONES or len(t) < 6:
        return [t]

    def go(rest: str) -> list[str] | None:
        if not rest:
            return []
        for i in range(len(rest), 1, -1):
            head = rest[:i]
            if head in vocab:
                tail = go(rest[i:])
                if tail is not None:
                    return [head] + tail
        return None

    parts = go(t)
    return parts if parts and len(parts) > 1 else [t]


def tokenize(text: str, lang: str) -> list[tuple[str, object]]:
    """Return tokens as ('num', int) | ('word', str) | ('sym', str).

    Number words are merged into 'num' tokens; Kannada stems are matched by prefix.
    """
    text = to_ascii_digits(text.lower())
    raw = [piece for tok in TOKEN_RE.findall(text) for piece in _split_fused(tok)]
    out: list[tuple[str, object]] = []
    i = 0
    while i < len(raw):
        t = raw[i]
        if t.isdigit():
            out.append(("num", int(t)))
        elif t in "+-*/×÷":
            out.append(("sym", {"×": "*", "÷": "/"}.get(t, t)))
        elif t.isascii():
            if t in EN_TENS:
                val = EN_TENS[t]
                if i + 1 < len(raw) and raw[i + 1] in EN_UNITS and 1 <= EN_UNITS[raw[i + 1]] <= 9:
                    val += EN_UNITS[raw[i + 1]]
                    i += 1
                out.append(("num", val))
            elif t in EN_UNITS:
                out.append(("num", EN_UNITS[t]))
            elif t == "hundred":
                out.append(("num", 100))
            elif t in EN_HOMOPHONES and lang == "en" and _homophone_is_number(raw, i):
                out.append(("num", EN_HOMOPHONES[t]))
            elif t == "x":
                out.append(("sym", "*"))
            else:
                out.append(("word", t))
        else:
            val = next((v for stem, v in KN_STEMS if t.startswith(stem)), None)
            if val is not None:
                out.append(("num", val))
            else:
                out.append(("word", t))
        i += 1
    return out


def _homophone_is_number(raw: list[str], i: int) -> bool:
    """'two' heard as 'to' only counts right next to an operator word.

    'add three to five' must stay 3 and 5; 'five plus to' means 5 + 2.
    """
    cues = {"plus", "minus", "times", "add", "subtract", "divided", "multiplied", "by", "from", "less"}
    prev_w = raw[i - 1] if i > 0 else ""
    next_w = raw[i + 1] if i + 1 < len(raw) else ""
    return prev_w in cues or next_w in cues


# Words that a sum or a word problem is made of. Nothing else is passed on to the AI provider.
SUM_WORDS = frozenset("""
    a an the is are was were am and or of in on at by with into from out up down off to for too it they them he she his her there
    we you have has had got get gets give gives gave given take takes took taken put puts add adds added plus minus times x
    more less fewer than left over remain remains remaining away lose loses lost find finds found buy buys bought sell sells sold
    eat eats ate eaten break breaks broke fly flies flew come comes came go goes went leave leaves share shares shared split
    divide divides divided multiply multiplied subtract subtracted sum total altogether together all both each every equally same
    how many much what which when if then now after before first second next last again double twice triple
    half pair pairs group groups row rows box boxes bag bags plate plates basket baskets pack packs set sets piece pieces
    rupee rupees day days week weeks hour hours minute minutes year years old equal equals makes make need needs
    big bigger small smaller number numbers count hundred thousand
""".split())
# Beginnings of Kannada words, because endings are joined to them.
KN_SUM_STEMS = ("ಕೂಡ", "ಕಳೆ", "ಗುಣ", "ಭಾಗ", "ಎಷ್ಟ", "ಉಳಿ", "ಇದೆ", "ಇವೆ", "ಇದ್ದ", "ಕೊಟ್ಟ", "ತಿಂದ", "ಒಟ್ಟ", "ಹೆಚ್ಚ", "ಕಡಿಮೆ", "ಮತ್ತ", "ಬಳಿ", "ಹಂಚ", "ಪ್ರತಿ", "ಸಮ")


def sum_words(text: str) -> str:
    """The question with every other word replaced by "…", so that a name or a place never leaves this server."""
    def keep(token: str) -> bool:
        t = token.lower()
        if not t.isascii():
            return t.startswith(KN_SUM_STEMS) or any(t.startswith(stem) for stem, _ in KN_STEMS)
        return not t.isalpha() or t in SUM_WORDS or t in EN_UNITS or t in EN_TENS or t in EN_HOMOPHONES
    # Long numbers can be a phone number.
    pieces = [t for tok in TOKEN_RE.findall(to_ascii_digits(text)) for t in _split_fused(tok)]
    out = [t if keep(t) and "'" not in t and not (t.isdigit() and len(t) > 4) else "…" for t in pieces]
    return " ".join(t for i, t in enumerate(out) if t != "…" or i == 0 or out[i - 1] != "…")
