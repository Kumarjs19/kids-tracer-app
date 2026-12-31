# Product direction (decision recorded 2026-12-28)

**Decision (project owner): Option A, a general children's learning app** for ages 5 to 8 (4 to 8 since 2026-12-31), in English and Kannada. This is the broadest of the three options in the latest review (A general app, B handwriting and worksheet platform, C India-focused personalised platform). The review itself listed A as "not my first choice" because it competes head-on with Khan Academy Kids, Duolingo ABC and ABCmouse, which have thousands of activities. That risk is accepted, so the plan below is built to manage it. This document records the decision and does not change any code.

## What option A means for the plan
1. **Content is the product.** Every review has named the same biggest gap: phonics, blending and reading; numeracy beyond 10; science and creativity; Kannada. Visual polish and more features cannot close it. Content work comes before further interface work.
2. **Content must be cheap to add and safe to ship.** Journeys are data (`learning_journeys.json`), validated by an automated test, and marked "draft" until an early-years educator reviews the wording. Each new subject should be a new journey file, not new code.
3. **Handwriting and tracing stay as the strength** inside the broader app, because they already work and competitors do not all do them well. The cursive, worksheet and assignment ideas in the review stay on the roadmap, after the content gap.
4. **Scope control:** with one developer and no authors, the app cannot match 4,000 activities. Aim for a small number of complete, reviewed journeys per subject, and treat each as done only when a teacher has reviewed it and children have tried it.

## Proposed order (to be confirmed)
| Step | What | Why first |
|---|---|---|
| 1 | Phonics journey: letter sounds, initial sounds, picture matching, blending, simple CVC words, short sentences | Biggest gap in every review; needs letter sounds (text-to-speech) |
| 2 | Numeracy: 11 to 20, counting on, comparing, number bonds to 10, then add and subtract | Extends the existing numbers journey and the maths quiz |
| 3 | Subject structure and Home: Reading, Maths, Science, Creativity each with a real journey; "continue where you stopped" shows the actual next lesson | Science card is "coming soon" today |
| 4 | Science and creativity starter journeys (for example living things, weather, shapes and patterns, drawing prompts) | Fills the empty cards |
| 5 | Rewards, stickers and a parent progress view | Engagement once there is more to do |
| 6 | Worksheet Studio, cursive joins and words, assignment portal | Strong differentiators, but each needs a server or large new data |
| 7 | Kannada literacy | Needs a Kannada educator to review script, stroke order, pronunciation and sequence first |

## Needed from the project owner
- **A reviewer:** an early-years educator for English, and a Kannada educator for step 7. Without them, content stays "draft".
- **A decision on devices:** the pilot uses Android phones and tablets only. No iOS or web.
- **Accounts** for Supabase and Gemini when step 6 and the AI gateway start (see `docs/HYBRID_AI_STAGE1_AUDIT_AND_PLAN.md`).

## Risks of option A
- Wide and shallow content can be worse than narrow and deep. Prefer finishing a journey over starting many.
- Marketing it as "AI-powered" or "complete curriculum" would not be honest yet.
- Each new subject needs educator review and a test with children before it is called ready.
