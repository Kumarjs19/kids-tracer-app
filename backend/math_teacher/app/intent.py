"""Rule-based understanding of maths questions (English + Kannada).

This runs first and needs no AI. If it cannot understand a question, the optional
LLM parser (llm.py) may propose an expression; either way numbers are computed by
safe_math, never by a model.
"""
from __future__ import annotations

from dataclasses import dataclass

from .words import tokenize

ADD_W = {"plus", "add", "added", "adding", "sum"}
SUB_W = {"minus", "subtract", "subtracted", "subtraction"}
MUL_W = {"times", "multiplied", "multiply", "multiplication"}
DIV_W = {"divided", "divide", "division"}
KN_ADD = ("ಕೂಡಿ", "ಸೇರಿಸಿ", "ಸೇರಿಸು", "ಪ್ಲಸ್", "ಸಂಕಲನ", "ಕೂಡು")
KN_SUB = ("ಕಳೆ", "ಮೈನಸ್", "ವ್ಯವಕಲನ")
KN_MUL = ("ಗುಣಿ", "ಗುಣಾಕಾರ", "ಟೈಮ್ಸ್")
KN_DIV = ("ಭಾಗಿ", "ಭಾಗಾಕಾರ", "ಹಂಚ")
EXPLAIN_EN = {"why", "explain", "how"}
EXPLAIN_KN = ("ಏಕೆ", "ಯಾಕೆ", "ಹೇಗೆ", "ವಿವರ", "ತಿಳಿಸ")
AFTER_KN, BEFORE_KN = ("ನಂತರ", "ಮುಂದಿನ"), ("ಮೊದಲು", "ಹಿಂದಿನ")
BIG_KN, SMALL_KN = ("ದೊಡ್ಡ",), ("ಚಿಕ್ಕ", "ಸಣ್ಣ")

# English word-problem cues
WP_SUB = {"ate", "eat", "eats", "lost", "lose", "gave", "give", "gives", "left", "remain",
          "remaining", "flew", "sold", "broke", "took", "takes", "spent", "popped", "away"}
WP_ADD = {"more", "altogether", "total", "together", "got", "gets", "get", "bought", "buy",
          "buys", "found", "find", "finds", "received", "receives", "another", "joined", "all"}
WP_MUL = {"each", "every", "groups", "rows", "boxes", "bags", "baskets", "packets", "plates"}
WP_DIV = {"share", "shared", "equally", "among", "between", "split"}


@dataclass
class Parsed:
    kind: str                       # "calc" | "number" | "explain_last"
    expression: str | None = None   # e.g. "5+3"
    number_op: str | None = None    # read | after | before | bigger | smaller
    values: tuple[int, ...] = ()
    explain: bool = False           # child asked "why"/"how"
    source: str = "rules"


def _kn_has(words: list[str], prefixes: tuple[str, ...]) -> bool:
    return any(w.startswith(p) for w in words for p in prefixes)


def parse(text: str, lang: str, last_result: int | None = None) -> Parsed | None:
    toks = tokenize(text, lang)
    nums = [int(v) for k, v in toks if k == "num"]
    words = [str(v) for k, v in toks if k == "word"]
    syms = [str(v) for k, v in toks if k == "sym"]
    wset = set(words)

    explain = bool(wset & EXPLAIN_EN) if lang == "en" else _kn_has(words, EXPLAIN_KN)
    op = _find_op(lang, words, syms)

    # --- number recognition ---------------------------------------------------
    num_op = _number_op(lang, words, nums, op)
    if num_op:
        return Parsed("number", number_op=num_op, values=tuple(nums[:2]), source="rules")

    # --- two operands + operator: the classic question ---------------------------
    # "Why is 5 plus 3 equal to 8?": use the two operands, ignore the claimed result.
    claims_equal = bool(wset & {"equal", "equals"}) or explain
    if op and (len(nums) == 2 or (len(nums) == 3 and claims_equal)):
        a, b = nums[:2]
        if lang == "en" and _english_swapped(words):
            a, b = b, a
        return Parsed("calc", expression=f"{a}{op}{b}", explain=explain)

    # --- follow-up: operator + one number applies to the previous answer ---------
    if op and len(nums) == 1 and last_result is not None:
        return Parsed("calc", expression=f"{last_result}{op}{nums[0]}", explain=explain)

    # --- "why?" with no numbers: explain the previous answer again ----------------
    if explain and not nums and last_result is not None:
        return Parsed("explain_last", explain=True)

    # --- simple English word problems (Kannada word problems need the LLM parser) -
    if lang == "en" and len(nums) == 2 and not op:
        wp = _word_problem(wset, nums)
        if wp:
            return Parsed("calc", expression=wp, source="rules-wordproblem", explain=explain)
    return None


def _find_op(lang: str, words: list[str], syms: list[str]) -> str | None:
    if syms:
        for s in syms:
            if s in "+-*/":
                return s
    if lang == "en":
        wset = set(words)
        if "take" in wset and ("away" in wset or "from" in wset):
            return "-"
        if "less" in wset and "than" in wset:
            return "-"
        for ws, o in ((ADD_W, "+"), (SUB_W, "-"), (MUL_W, "*"), (DIV_W, "/")):
            if wset & ws:
                return o
        return None
    for prefixes, o in ((KN_ADD, "+"), (KN_SUB, "-"), (KN_MUL, "*"), (KN_DIV, "/")):
        if _kn_has(words, prefixes):
            return o
    return None


def _english_swapped(words: list[str]) -> bool:
    """'subtract 3 from 10' and '3 less than 10' both mean 10 - 3."""
    w = set(words)
    return ("from" in w and bool(w & (SUB_W | {"take"}))) or ("less" in w and "than" in w)


def _number_op(lang: str, words: list[str], nums: list[int], op: str | None) -> str | None:
    if op or not nums:
        return None
    w = set(words)
    if lang == "en":
        if "after" in w or "next" in w:
            return "after"
        if "before" in w or "previous" in w:
            return "before"
        if len(nums) == 2 and w & {"bigger", "greater", "larger", "biggest"}:
            return "bigger"
        if len(nums) == 2 and w & {"smaller", "fewer", "smallest"}:
            return "smaller"
        if len(nums) == 1 and (w & {"number", "digit", "numeral"} or not words):
            return "read"
        return None
    if _kn_has(words, AFTER_KN):
        return "after"
    if _kn_has(words, BEFORE_KN):
        return "before"
    if len(nums) == 2 and _kn_has(words, BIG_KN):
        return "bigger"
    if len(nums) == 2 and _kn_has(words, SMALL_KN):
        return "smaller"
    if len(nums) == 1 and (_kn_has(words, ("ಸಂಖ್ಯೆ",)) or not words):
        return "read"
    return None


def _word_problem(w: set[str], nums: list[int]) -> str | None:
    a, b = nums
    if w & WP_DIV:
        return f"{a}/{b}"
    if w & WP_SUB:
        return f"{a}-{b}"
    if (w & WP_MUL) and ("many" in w or "total" in w or "altogether" in w):
        return f"{a}*{b}"
    if w & WP_ADD:
        return f"{a}+{b}"
    return None
