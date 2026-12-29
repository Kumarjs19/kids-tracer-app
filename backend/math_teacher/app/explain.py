"""Child-friendly explanations built from VERIFIED results (ages 5-8).

Text is assembled from fixed templates around numbers that safe_math computed, so
nothing a model says can introduce a wrong number. Kannada wording should be
reviewed by a native speaker before release.
"""
from __future__ import annotations

from .safe_math import EvalResult, Step
from .words import say

MAX_COUNT_STEPS = 10


def _seq(values: list[int], lang: str) -> str:
    return ", ".join(say(v, lang) for v in values)


def _step_text(s: Step, lang: str) -> list[str]:
    a, b, r = s.a, s.b, s.result
    A, B, R = say(a, lang), say(b, lang), say(r, lang)
    out: list[str] = []
    if s.op == "+":
        if 0 < b <= MAX_COUNT_STEPS:
            counting = _seq([a + i for i in range(1, b + 1)], lang)
            out = ([f"Start with {A}. Now count {B} more: {counting}.",
                    f"We stopped at {R}, so {A} plus {B} is {R}."] if lang == "en" else
                   [f"{A} ರಿಂದ ಪ್ರಾರಂಭಿಸಿ. ಇನ್ನೂ {B} ಎಣಿಸಿ: {counting}.",
                    f"ನಾವು {R} ರಲ್ಲಿ ನಿಂತೆವು. ಹಾಗಾಗಿ {A} ಮತ್ತು {B} ಕೂಡಿದರೆ {R}."])
        else:
            out = ([f"Put {A} and {B} together. That makes {R}."] if lang == "en" else
                   [f"{A} ಮತ್ತು {B} ಒಟ್ಟಿಗೆ ಸೇರಿಸಿದರೆ {R} ಆಗುತ್ತದೆ."])
    elif s.op == "-":
        if 0 < b <= MAX_COUNT_STEPS:
            counting = _seq([a - i for i in range(1, b + 1)], lang)
            out = ([f"Start with {A}. Now count back {B}: {counting}.",
                    f"We stopped at {R}, so {A} minus {B} is {R}."] if lang == "en" else
                   [f"{A} ರಿಂದ ಪ್ರಾರಂಭಿಸಿ. {B} ಹಿಂದಕ್ಕೆ ಎಣಿಸಿ: {counting}.",
                    f"ನಾವು {R} ರಲ್ಲಿ ನಿಂತೆವು. ಹಾಗಾಗಿ {A} ರಲ್ಲಿ {B} ಕಳೆದರೆ {R}."])
        else:
            out = ([f"Take {B} away from {A}. What is left is {R}."] if lang == "en" else
                   [f"{A} ರಲ್ಲಿ {B} ತೆಗೆದರೆ {R} ಉಳಿಯುತ್ತದೆ."])
    elif s.op == "*":
        if 1 < b <= MAX_COUNT_STEPS and a > 0:
            counting = _seq([a * i for i in range(1, b + 1)], lang)
            out = ([f"Multiplying means making equal groups. Make {B} groups of {A}.",
                    f"Count them: {counting}.",
                    f"So {A} times {B} is {R}."] if lang == "en" else
                   [f"ಗುಣಿಸುವುದು ಎಂದರೆ ಸಮಾನ ಗುಂಪುಗಳನ್ನು ಮಾಡುವುದು. {A} ರ {B} ಗುಂಪುಗಳು ಮಾಡಿ.",
                    f"ಎಣಿಸಿ: {counting}.",
                    f"ಹಾಗಾಗಿ {A} ಗುಣಿಸು {B} ಎಂದರೆ {R}."])
        else:
            out = ([f"{A} times {B} is {R}."] if lang == "en" else [f"{A} ಗುಣಿಸು {B} ಎಂದರೆ {R}."])
    else:  # division
        q = r
        rem = s.remainder or 0
        QB = say(q * b, lang)
        if lang == "en":
            out = [f"Dividing means sharing equally. Share {A} into {B} equal groups.",
                   f"Each group gets {R}, because {R} times {B} is {QB}."]
            if rem:
                out.append(f"{say(rem, lang)} is left over, because {QB} plus {say(rem, lang)} makes {A}.")
        else:
            out = [f"ಭಾಗಿಸುವುದು ಎಂದರೆ ಸಮಾನವಾಗಿ ಹಂಚುವುದು. {A} ಅನ್ನು {B} ಸಮಾನ ಗುಂಪುಗಳಾಗಿ ಹಂಚಿ.",
                   f"ಪ್ರತಿ ಗುಂಪಿಗೆ {R} ಸಿಗುತ್ತದೆ, ಏಕೆಂದರೆ {R} ಗುಣಿಸು {B} ಎಂದರೆ {QB}."]
            if rem:
                out.append(f"{say(rem, lang)} ಉಳಿಯುತ್ತದೆ, ಏಕೆಂದರೆ {QB} ಮತ್ತು {say(rem, lang)} ಕೂಡಿದರೆ {A}.")
    return out


def build(ev: EvalResult, lang: str) -> tuple[list[str], str, str]:
    """Return (steps, short_answer, spoken_text) for an evaluated expression."""
    steps: list[str] = []
    for s in ev.steps:
        steps.extend(_step_text(s, lang))
    r = say(ev.result, lang)
    if ev.remainder:
        rem = say(ev.remainder, lang)
        short = (f"{r}, with {rem} left over" if lang == "en" else f"{r}, {rem} ಉಳಿಯುತ್ತದೆ")
    else:
        short = r
    praise = "Great question!" if lang == "en" else "ಒಳ್ಳೆಯ ಪ್ರಶ್ನೆ!"
    lead = f"The answer is {short}." if lang == "en" else f"ಉತ್ತರ {short}."
    spoken = " ".join([praise, lead, *steps])
    return steps, short, spoken


def number_answer(op: str, values: tuple[int, ...], lang: str) -> tuple[str, str] | None:
    """Number recognition. Returns (short_answer, spoken_text) or None."""
    en = lang == "en"
    if op == "read" and len(values) >= 1:
        n = values[0]
        digits = " ".join(str(n))
        txt = (f"This number is {say(n, lang)}. It is written with the digits {digits}." if en
               else f"ಈ ಸಂಖ್ಯೆ {say(n, lang)}. ಇದನ್ನು {digits} ಎಂದು ಬರೆಯುತ್ತಾರೆ.")
        return say(n, lang), txt
    if op == "after" and values:
        n = values[0]
        txt = (f"After {say(n, lang)} comes {say(n + 1, lang)}." if en
               else f"{say(n, lang)} ರ ನಂತರ {say(n + 1, lang)} ಬರುತ್ತದೆ.")
        return say(n + 1, lang), txt
    if op == "before" and values:
        n = values[0]
        if n == 0:
            return None
        txt = (f"Before {say(n, lang)} comes {say(n - 1, lang)}." if en
               else f"{say(n, lang)} ರ ಮೊದಲು {say(n - 1, lang)} ಬರುತ್ತದೆ.")
        return say(n - 1, lang), txt
    if op in ("bigger", "smaller") and len(values) == 2:
        a, b = values
        if a == b:
            return (say(a, lang), (f"Both numbers are {say(a, lang)}. They are the same!" if en
                                   else f"ಎರಡೂ ಸಂಖ್ಯೆಗಳು {say(a, lang)}. ಅವು ಒಂದೇ!"))
        big, small = max(a, b), min(a, b)
        pick = big if op == "bigger" else small
        word = ("bigger" if op == "bigger" else "smaller")
        kn_word = "ದೊಡ್ಡದು" if op == "bigger" else "ಚಿಕ್ಕದು"
        txt = (f"{say(pick, lang)} is {word} than {say(small if op == 'bigger' else big, lang)}." if en
               else f"{say(pick, lang)} {kn_word}, {say(small if op == 'bigger' else big, lang)} ಕ್ಕಿಂತ.")
        return say(pick, lang), txt
    return None


MSG = {
    "redirect": (
        "I can only help with maths. Try asking: what is five plus three?",
        "ನಾನು ಗಣಿತದ ಪ್ರಶ್ನೆಗಳಿಗೆ ಮಾತ್ರ ಸಹಾಯ ಮಾಡಬಲ್ಲೆ. ಹೀಗೆ ಕೇಳಿ: ಐದು ಮತ್ತು ಮೂರು ಕೂಡಿದರೆ ಎಷ್ಟು?",
    ),
    "negative": (
        "That one goes below zero. We have not learned that yet. Try a smaller number to take away.",
        "ಇದು ಸೊನ್ನೆಗಿಂತ ಕೆಳಗೆ ಹೋಗುತ್ತದೆ. ಅದನ್ನು ನಾವು ಇನ್ನೂ ಕಲಿತಿಲ್ಲ. ಕಡಿಮೆ ಸಂಖ್ಯೆಯನ್ನು ಕಳೆಯಲು ಪ್ರಯತ್ನಿಸಿ.",
    ),
    "div_zero": (
        "We cannot share something into zero groups. Try dividing by a number bigger than zero.",
        "ಸೊನ್ನೆ ಗುಂಪುಗಳಾಗಿ ಹಂಚಲು ಸಾಧ್ಯವಿಲ್ಲ. ಸೊನ್ನೆಗಿಂತ ದೊಡ್ಡ ಸಂಖ್ಯೆಯಿಂದ ಭಾಗಿಸಿ ನೋಡಿ.",
    ),
    "too_big": (
        "That number is too big for me right now. Try smaller numbers.",
        "ಈ ಸಂಖ್ಯೆ ಈಗ ನನಗೆ ತುಂಬಾ ದೊಡ್ಡದು. ಚಿಕ್ಕ ಸಂಖ್ಯೆಗಳನ್ನು ಪ್ರಯತ್ನಿಸಿ.",
    ),
    "unsupported": (
        "I did not understand that maths question. Try: what is ten minus four?",
        "ಆ ಗಣಿತ ಪ್ರಶ್ನೆ ನನಗೆ ಅರ್ಥವಾಗಲಿಲ್ಲ. ಹೀಗೆ ಕೇಳಿ: ಹತ್ತರಿಂದ ನಾಲ್ಕು ಕಳೆದರೆ ಎಷ್ಟು?",
    ),
    "limit": (
        "That is all the maths questions for today. Come back tomorrow!",
        "ಇಂದಿನ ಗಣಿತ ಪ್ರಶ್ನೆಗಳು ಮುಗಿದವು. ನಾಳೆ ಮತ್ತೆ ಬನ್ನಿ!",
    ),
    "busy": (
        "I need a little rest. Please try again in a moment.",
        "ನನಗೆ ಸ್ವಲ್ಪ ವಿಶ್ರಾಂತಿ ಬೇಕು. ಸ್ವಲ್ಪ ಸಮಯದ ನಂತರ ಮತ್ತೆ ಪ್ರಯತ್ನಿಸಿ.",
    ),
}


def message(key: str, lang: str) -> str:
    en, kn = MSG[key]
    return kn if lang == "kn" else en
