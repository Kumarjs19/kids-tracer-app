# KidsTracer — Current Project Status

> Last handover baseline: 2026-12-30. This file is a concise handover based on the repository README; it is not a claim that every feature has been freshly built or tested.

## Product
Android learning app for children aged 4–8, built with Kotlin and Jetpack Compose. English learning and initial Kannada content. Preserve the handwriting and tracing foundation.

## Reported capabilities (from README)
- Writing journey with seven stages, stroke-direction guidance, demonstration and spaced review.
- Worksheet creation, preview, tracing, printing and PDF export.
- Guided English learning journeys, stories, listening activities and adaptive practice.
- Maths, abacus, shapes and introductory science journeys.
- Kannada letters, words, numbers, days and months; content remains draft and Kannada stroke order is not taught.
- Teacher/parent dashboard, assignments, multiple child profiles on one device.
- Local backup and restore.
- Maths Teacher backend integration and a voice quiz pilot.

## Important product constraints
- Much of the educational content is explicitly marked DRAFT and needs teacher review before being represented as curriculum-approved.
- Kannada stroke order must not be invented; use teacher-verified data.
- Child voice/privacy behavior and parent PIN protections must be preserved.
- API keys must remain on the backend, never in the APK.
- Maths answers must continue to be validated by deterministic code, not trusted to AI.

## Build and test references
See the repository README for environment requirements and canonical commands. It currently documents:
- Android: JDK 17, Android SDK 36, Android 7/API 24 or later.
- Unit tests: `./gradlew :app:testDebugUnitTest`
- Instrumented tests: `./gradlew :app:connectedDebugAndroidTest` (requires device/emulator).
- Backend: `cd backend/math_teacher && pytest`

No build or test has been run as part of creating this handover file.

## Known / pending items listed in README
- Kannada stroke data awaits teacher verification.
- Multi-device accounts are not built.
- Educational content requires teacher approval.
- Recorded English letter sounds are not yet included.
- Voice recognition pilot requires device/language testing.

## Current task tracking
Update this section when a task is completed. Keep entries short and factual.

| Status | Item | Notes |
|---|---|---|
| Baseline | Existing feature set | Refer to README and relevant source files; verify before changing. |
| Pending | Teacher review of draft content | Do not claim curriculum validation without evidence. |
| Pending | Kannada stroke data | Await teacher-verified stroke order. |
| Pending | Multi-device accounts | Not listed as implemented in README. |

## Next recommended engineering steps
1. Verify current main branch builds and unit tests on the local development machine.
2. Review high-priority open bugs and recent test failures before starting new features.
3. Select one bounded feature or defect per branch.
4. Add or update tests with each change.
5. Keep this file synchronized with verified changes only.
