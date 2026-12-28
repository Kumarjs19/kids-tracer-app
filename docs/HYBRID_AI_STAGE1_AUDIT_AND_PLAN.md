# Hybrid AI and adaptive learning — Stage 1: audit and plan

Nothing in this document has been built yet. It is the design checkpoint the brief asks for.
Everything under "Current state" comes from the repository and its tests on branch `feature/learning-modes`.

## 1. Current state against the brief

| Brief assumes | What the repository actually has |
|---|---|
| Room database | **Not present.** All local data is JSON in SharedPreferences (profiles, progress, assignments, submissions, mastery, saved work). |
| WorkManager, CameraX, ML Kit | **Not present.** Camera photos use the system camera (`TakePicture`); there is no OCR and no ink recognition. |
| Deterministic stroke scoring | **Present** (`StrokeAnalyzer`): on-line %, coverage, stroke count, direction, wobble, skipped. Weights are fixed in code, not configurable; there is no timing, start-point or stroke-order metric, and no DTW. |
| Mastery / weak-area / revision engine | **Present, for letters and numbers only** (`learning/`): 5 levels, hints counted, spaced revision. Not connected to maths, abacus or worksheets; no concept graph. |
| FastAPI gateway | **One small service** (`backend/math_teacher`): deterministic `safe_math`, optional LLM explanation (key on the server only), per-user quota, 62 tests. No auth, no database, no sync endpoints. |
| Parent / teacher dashboards | On-phone only (Student, Parent, Teacher). No server accounts, so School / Admin / Super user do not exist yet. |
| Offline-first | Already true: tracing, lessons, quizzes and saved work need no network. The AI Maths Teacher is the only online feature. |
| Supabase PostgreSQL, RLS, tenants, consent records | Nothing exists. |

## 2. Corrections to the brief before building on it

1. **minSdk.** ML Kit Digital Ink needs API 23; the app is minSdk 21. Either raise minSdk (drops very old phones) or gate the feature. Needs your decision.
2. **Kannada recognition is unproven.** It must be tested on real devices before it is offered. Today there is no Kannada tracing at all (blocked on a teacher's stroke order), so recognition would have nothing to compare against.
3. **OCR is not a handwriting grader.** Even for English, printed-text OCR on children's handwriting is unreliable. Keep the brief's own rule: parent confirms, nothing is silently marked wrong, never used as a score.
4. **Prices in the brief are not verified.** I have not checked the model prices, Supabase tier or exchange rate it quotes. The cost table must be re-done from the providers' current pages before it is used as a budget.
5. **Room.** Moving from SharedPreferences is worthwhile only for the event queue and attempt history (large, append-only, needs sync and migrations). Profiles and settings can stay as they are.

## 3. Proposed order (matches section 13 of the brief)

**Phase A — Intelligent tracing (no network, no new libraries).**
Make the existing analyser configurable (weights in one data class) and add start-point, stroke-order and timing-independent path similarity. Tests: identical strokes give identical scores; reversed or missing strokes are flagged; slow writing is not penalised.
Acceptance: your list in section 11 (consistency, reversed/missing stroke detection).

**Phase B — Shared concept mastery.**
Add a concept graph (data file), tag every activity (tracing, maths operations, abacus, lessons) with concepts, and feed attempts from all of them into the existing mastery tracker. Every recommendation carries its evidence ("3 of last 4 attempts used hints"). Wording never labels a child.

**Phase C — Offline-first data layer.**
Room for activity events plus a sync queue (idempotent event ids), WorkManager for retry. Content cache with versioned schemas. Tests: migrations, duplicate-free sync, airplane mode.

**Phase D — Gateway and AI.**
Extend `backend/math_teacher` into the modular gateway: `/api/v1/learning/sync`, `/mastery`, `/recommendations`, `/ai/tutor`, `/ai/parent-summary`, provider interface behind configuration, quotas and cost metering, prewritten fallbacks. The LLM never decides a maths answer; the existing `safe_math` stays the authority.
Needs: hosting choice, database choice, sign-in method.

**Phase E — Camera worksheet reading (assisted, experimental, English digits/letters only).**
CameraX, blur/light checks, local OCR, parent confirmation, temp image deleted. Kannada stays off.

## 4. Privacy defaults (unchanged from the brief, and already how the app behaves)
No raw strokes, photos or audio leave the phone; only derived scores sync, and only after a parent's consent record exists. No keys in the APK. DPDP consent, retention, export and deletion flows need review by a lawyer before any public release.

## 5. Decisions (28 Dec)
1. Database and hosting: **Supabase** (PostgreSQL). Cost to be re-checked against its current pricing page.
2. minSdk: **raised from 21 to 23** (Android 6), so on-device ink recognition can be evaluated.
3. Hosted AI provider: **Google Gemini** (confirmed). The project owner holds the Gemini / Google Cloud and Supabase accounts. Whether the paid tier keeps pilot inputs out of model training must be checked in Google's current terms before any child data is sent. The provider stays behind a configuration switch; the existing OpenAI-based helper in `backend/math_teacher` is not removed.
4. Sign-in: **parent email sign-in** is enough for the 20-child pilot.

Still open: the legal review of consent and deletion flows.

## 6. Progress
- Phase A started: tracing score now has configurable weights (`ScoreWeights`) and measures path similarity, direction, start point, stroke order and completion. Slow writing is not penalised; the same strokes always give the same score. Unit tests cover perfect, reversed, out-of-order, missing-stroke and skipped attempts.

## 7. Gateway: FastAPI, not Edge Functions
Supabase provides the database, parent email sign-in and row-level security. The AI gateway stays in FastAPI (`backend/math_teacher`), because the arithmetic authority (`safe_math`), the quotas and 62 tests already live there in Python, and a rewrite in another runtime would throw them away. The Gemini key lives only in the gateway's environment. The Android app holds only the public Supabase URL and anon key.
**What may be sent to the model:** a target letter or concept, the child's age band and a few derived numbers. Raw strokes, photos and audio are not sent. (A design that sends "tracing images or strokes" to Gemini would contradict the privacy defaults above and is not planned.)
Draft schema and row-level security: `backend/supabase/migrations/0001_pilot_schema.sql` (not applied anywhere).
