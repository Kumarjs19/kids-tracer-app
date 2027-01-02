# Kids Tracer maths teacher backend

Maths-only voice teacher service for ages 4-8 (English and Kannada). The Android app sends the
recognised question text; the server understands it, **computes the answer itself**, and returns
a spoken explanation. AI keys live only here, never in the APK.

## Run
    pip install -r requirements.txt
    uvicorn app.main:app --host 0.0.0.0 --port 8000      # works with no AI key (rules only)
    python -m pytest -q

Optional environment variables:
| Variable | Purpose |
|---|---|
| `OPENAI_API_KEY` | Enables the LLM fallback parser for unusual phrasing and word problems |
| `OPENAI_MODEL` | Default `gpt-4o-mini` |
| `EXPLAIN_WITH_LLM` | `true` (default) lets the model phrase "why" explanations; output is verified |
| `MAX_QUESTIONS_PER_DAY` | Hard server ceiling per install (default 30) |
| `GLOBAL_LLM_DAILY` | Daily cap on model calls across all users (default 2000) |

## How a question is handled
1. Rate/daily limit per anonymous install id (`X-Install-Id`).
2. Rule-based parser (English + Kannada; operators, number words, simple word problems, number recognition, follow-ups).
3. If rules fail and a key is set, the LLM may only propose an arithmetic expression (strict JSON, regex-checked).
4. `safe_math.evaluate` computes the result (restricted AST; whole numbers; max 2 operations; no negatives).
5. Explanation text comes from fixed templates around the verified numbers. If the LLM phrases it, every number in its text must be one of the verified numbers and the result must appear, or the template is used.
6. Anything not recognised as maths gets a fixed polite redirect. No free-form chat exists.

## API
`POST /v1/math/ask` with header `X-Install-Id`, body
`{"text": "...", "language": "en"|"kn", "context": {"expression": "5+3"}}` (context optional, for follow-ups).
Returns `kind` (answer, number, redirect, limit, error), `spoken_text`, `answer_text`, `expression`, `result`, `remainder`, `steps`, `context`.

## Known limits / before real users
- Question text is not logged or stored. Counters are in memory and reset on restart (use Redis/Postgres later).
- `X-Install-Id` is anonymous and spoofable: it limits accidents, not attackers. Real auth arrives with the Supabase milestone.
- Kannada rule parsing covers number words up to 100 with case endings and common operator verbs; compound numbers such as 25 only work as digits. Kannada explanation wording needs native-speaker review.
- The OpenAI calls (`llm.py`) are tested with a fake client only, not against the live API.
- Deploy behind HTTPS only.
