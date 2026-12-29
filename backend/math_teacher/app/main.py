"""Kids Tracer maths teacher backend.

Run:  uvicorn app.main:app --host 0.0.0.0 --port 8000
Env:  OPENAI_API_KEY (optional), OPENAI_MODEL, EXPLAIN_WITH_LLM=true|false,
      MAX_QUESTIONS_PER_DAY (default 30), GLOBAL_LLM_DAILY (default 2000)

Privacy: question text is never logged or stored. Only an anonymous install id is
used, for rate limiting. The AI provider, if there is one, gets only numbers and sum words:
names and all other words are replaced before (see words.sum_words).
"""
from __future__ import annotations

import os
import re

from fastapi import FastAPI, Header, HTTPException

from . import explain, intent
from .llm import LlmClient, from_env, valid_parse, verify_explanation
from .quota import Quota
from .safe_math import EvalResult, MathError, evaluate
from .schemas import AskRequest, AskResponse, Context
from .words import sum_words, tokenize

INSTALL_ID_RE = re.compile(r"^[A-Za-z0-9-]{8,64}$")
MAX_NUMBER = 1000


def create_app(llm: LlmClient | None = None, quota: Quota | None = None,
               explain_with_llm: bool | None = None) -> FastAPI:
    app = FastAPI(title="Kids Tracer Maths Teacher", docs_url=None, redoc_url=None)
    q = quota or Quota(
        per_install_daily=int(os.getenv("MAX_QUESTIONS_PER_DAY", "30")),
        global_llm_daily=int(os.getenv("GLOBAL_LLM_DAILY", "2000")),
    )
    client = llm if llm is not None else from_env()
    use_llm_explain = (os.getenv("EXPLAIN_WITH_LLM", "true").lower() == "true"
                       if explain_with_llm is None else explain_with_llm)

    def reply(kind: str, lang: str, key: str, ctx: Context | None = None) -> AskResponse:
        text = explain.message(key, lang)
        return AskResponse(kind=kind, language=lang, spoken_text=text, answer_text=text,
                           context=ctx, source="rules")

    @app.get("/health")
    def health() -> dict:
        return {"ok": True, "llm": client is not None}

    @app.post("/v1/math/ask", response_model=AskResponse)
    async def ask(req: AskRequest, x_install_id: str = Header(default="")) -> AskResponse:
        if not INSTALL_ID_RE.match(x_install_id):
            raise HTTPException(status_code=400, detail="missing or invalid X-Install-Id")
        lang = req.language

        blocked = q.check_and_count(x_install_id)
        if blocked:
            return reply("limit", lang, blocked, req.context)

        # Re-derive previous context on the server; never trust a client-supplied result.
        last_expr, last_result = None, None
        if req.context:
            try:
                last_result = evaluate(req.context.expression).result
                last_expr = req.context.expression
            except MathError:
                pass
        keep_ctx = Context(expression=last_expr) if last_expr else None

        parsed = intent.parse(req.text, lang, last_result)

        # Optional LLM fallback for unusual phrasing and word problems.
        if parsed is None and client is not None and q.llm_allowed():
            q.count_llm()
            expr = valid_parse(await client.parse(sum_words(req.text), lang, last_expr))
            if expr:
                parsed = intent.Parsed("calc", expression=expr, source="llm")

        if parsed is None:
            return reply("redirect", lang, "redirect", keep_ctx)

        if parsed.kind == "number":
            return number_reply(parsed, lang, keep_ctx)

        expression = parsed.expression if parsed.kind == "calc" else last_expr
        if not expression:
            return reply("redirect", lang, "redirect", keep_ctx)
        try:
            ev = evaluate(expression)
        except MathError as e:
            return reply("error", lang, e.code, keep_ctx)

        steps, short, spoken = explain.build(ev, lang)
        if use_llm_explain and client is not None and parsed.explain and q.llm_allowed():
            q.count_llm()
            nice = await client.explain(expression, short, steps, lang)
            if nice and verify_explanation(nice, allowed_numbers(ev, steps, lang), ev.result, lang):
                spoken = nice.strip()  # `steps` stay as the verified template text
        return AskResponse(kind="answer", language=lang, spoken_text=spoken, answer_text=short,
                           expression=expression, result=ev.result, remainder=ev.remainder,
                           steps=steps, context=Context(expression=expression), source=parsed.source)

    def number_reply(parsed: intent.Parsed, lang: str, ctx: Context | None) -> AskResponse:
        vals = parsed.values
        need = 2 if parsed.number_op in ("bigger", "smaller") else 1
        if len(vals) < need or any(v > MAX_NUMBER for v in vals):
            return reply("error", lang, "too_big" if vals and max(vals) > MAX_NUMBER else "unsupported", ctx)
        out = explain.number_answer(parsed.number_op or "", vals, lang)
        if out is None:
            return reply("error", lang, "unsupported", ctx)
        short, spoken = out
        return AskResponse(kind="number", language=lang, spoken_text=spoken, answer_text=short,
                           context=ctx, source="rules")

    return app


def allowed_numbers(ev: EvalResult, steps: list[str], lang: str) -> set[int]:
    nums = {ev.result}
    if ev.remainder:
        nums.add(ev.remainder)
    for s in ev.steps:
        nums.update({s.a, s.b, s.result})
        if s.remainder:
            nums.add(s.remainder)
    for line in steps:
        nums.update(int(v) for k, v in tokenize(line, lang) if k == "num")
    return nums


app = create_app()
