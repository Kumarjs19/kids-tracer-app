# KidsTracer — engineering and education review, and roadmap

Status: working notes. Everything below is from the repository and its tests, not from classroom use.
Nothing here has been tried with children yet, and no automated test can show that it will work for them.

## 1. What exists (inventory)

| Area | State |
|---|---|
| Letter / number tracing (62 print glyphs) | Works. Stroke order and direction enforced, undo, erase, ink colour, resume. |
| Cursive (52 glyphs) | Works. Single-line letters only; no joins or words yet. |
| Pre-writing lines, curves, loops, 5 shapes | Works (12 patterns). |
| Worksheets | Planner, parser, 6 rulings, printing to PDF, full-page writing screen with zoom, pen colours, undo, eraser, save and resume. |
| Free trace over a photo / image / PDF | Works. |
| Arithmetic quiz, abacus, voice quiz, AI Maths Teacher | Present. Voice depends on the device's recogniser; the Maths Teacher needs a reachable backend. |
| Profiles, assignments, submissions, review, analytics | On this phone only (Student, Parent, Teacher). School, Admin and Super user need a server. |
| Guided lessons (new) | Letters to reading, Numbers to maths. See section 4. |

## 2. Findings

### Education
1. **Activities were separate; a child needs a path.** Added guided lessons: meet → (count) → trace → find → remember.
2. **Progress was a score.** A level now needs correct answers with no hints, and a later recall after a gap. Speed is never used.
3. **Feedback judged more than it taught.** Wrong answers now explain the next step ("Ball starts with B") and offer a hint; look-alike letters (b/d/p/q, 6/9) are used as wrong options on purpose.
4. **Difficulty is the same for every child.** Still open: pick starting level from a short check, not from age alone.
5. **Kannada.** Kannada *speech* exists; Kannada *script* does not. It must not be offered until a Kannada educator has confirmed the characters, stroke order, vowel signs and conjuncts. No Kannada content has been guessed.

### Engineering
1. **Content was code.** The new lessons read `learning_journeys.json` (versioned schema, `review_status: draft`). Adding a journey or item needs no code change; tests check every item.
2. **Shared learning logic.** `learning/` holds the model, question factory and mastery tracker with no Android dependency, so all of it is unit-tested. Tracing, maths and abacus should move onto the same tracker next.
3. **Per-learner data.** Mastery and saved work are keyed by the selected student.
4. **Analytics.** Attempts, hints and mistakes are now stored per item. The parent dashboard does not show them yet.
5. **Open risks:** one shared PIN for Parent and Teacher; debug-signed builds; the AI backend needs hosting and rate limits; Compose screens are only compiled in CI (no on-device tests).

## 3. Roadmap

1. (done) Worksheet tools: undo, colour, save and resume.
2. (done) Lesson engine, mastery levels, revision schedule, two journeys.
3. Show mastery, hints and mistakes on the parent dashboard; add a "ready to revise" nudge.
4. Phonics: letter sounds with text-to-speech; word building (CVC words) using the cursive/print tracing.
5. Number sense: ten frames, number bonds, linking the abacus to the number being learned; place value; word problems.
6. Shapes and patterns journey using the 5 traceable shapes.
7. Science and creativity journeys (observe → predict → explain), drawing projects, unplugged coding sequences.
8. Kannada script journey: only after educator review of the glyph list and stroke order.
9. Server: sign-in, School / Admin / Super user, sync; AI feedback behind the backend with child-safe limits.

## 4. How a lesson and its assessment work

Steps (set per journey in the content file): **Meet** (picture, word, sound cue) → **Count** (numbers) → **Trace** → **Find** (pick among look-alikes) → **Remember** (nothing to copy).
A question answered right on the first try with no hint counts as independent.
Levels: Introduced → Practising → Developing (2 independent lessons in a row) → Mastered (3) → Retained (two successful revisions after the planned gaps).
Revision gaps: 1, 3, 7, 14, 30 days. Forgetting after a gap steps back one level and brings the item back in 10 minutes.

## 5. Content schema (`assets/learning_journeys.json`, v1.0.0)

`journeys[]`: `id`, `title`, `emoji`, `blurb`, `steps[]` (MEET, COUNT, TRACE, FIND, RECALL), `items[]`.
`items[]`: `id`, `symbol`, `cue`, `emoji`, `quantity` (numbers), `confusable[]`.
All wording is draft and needs review by an early-years educator before release.

## Voice in guided lessons (not yet committed)
- **What it does:** each lesson question is read aloud, with "Hear it" and "Slowly" buttons. The child can tap "Say it" and answer by voice, or tap an answer. Spoken and tapped answers are marked the same way. Feedback is spoken: praise for a right answer, the explanation plus "Try again" for a wrong one.
- **Matching** (`VoiceAnswers.kt`, pure Kotlin, 8 tests): letters are accepted as "b", "bee", "the letter b", "B for ball" or "ball". Numbers are accepted as words or digits. If the heard words fit more than one option, or none, the app asks again. Not understanding is never marked wrong. The answer check stays deterministic; no LLM is involved.
- **Privacy:** the microphone opens only after a tap, offline recognition is preferred, and neither audio nor the heard words are stored.
- **Limits:** English only, because all journey content is English. Kannada voice questions need Kannada content reviewed by an educator first. Recognition of single letters is unreliable on some phones; that needs checking on real devices. Pronunciation practice and open conversation are not built.
- **Content validation:** the test now fails on duplicate look-alikes, a symbol listed as its own look-alike, or a look-alike outside its journey. It caught the two duplicates in the review and a third defect (the number 6 listed itself).
