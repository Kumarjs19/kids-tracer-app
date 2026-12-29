# KidsTracer — Claude Desktop Development Instructions

## Mission
Act as the lead Android/Kotlin engineer for KidsTracer. Improve the existing app without weakening its handwriting-first learning experience, offline behavior, child safety, or working features.

## Read first
1. Read `CURRENT_STATUS.md`.
2. Read the relevant section of `README.md` only when needed.
3. Inspect only files directly relevant to the assigned task.
4. Do not scan the whole repository unless the task genuinely requires it.

## Non-negotiable product rules
- Preserve existing working learning journeys and handwriting/tracing fundamentals.
- Keep offline-first behavior where the feature is expected to work offline.
- Do not guess Kannada stroke order or unverified educational facts; require teacher-verified source material.
- Keep child voice and personal data handling consistent with existing parent controls and privacy rules.
- Never put API keys or secrets in the Android app or repository.
- Preserve compatibility with the project's existing Android, Kotlin, Gradle and Jetpack Compose versions.
- Follow established architecture and naming patterns before proposing new abstractions.

## Token/context efficiency
- Do not repeatedly read unchanged files.
- Do not print entire files or full successful build logs.
- Prefer targeted searches and focused file reads.
- Avoid spawning subagents for routine tasks.
- Do not perform unrelated refactoring, formatting or dependency upgrades.
- Use the smallest complete change that meets the acceptance criteria.
- If context becomes large, summarize decisions and continue in a fresh task using the status file.

## Task execution
For each task:
1. Restate the objective in one sentence.
2. List the acceptance criteria and any assumptions.
3. Inspect the smallest relevant set of files.
4. Give a brief plan before broad or risky changes.
5. Implement the task.
6. Run the narrowest relevant tests first.
7. Run the full unit-test/build command when appropriate.
8. Inspect `git diff --check` and `git diff --stat`; review the actual diff.
9. Update `CURRENT_STATUS.md` only if project status, known issues or next steps changed.
10. Report changed files, tests, build result, risks and a suggested commit message.

## Safety and Git
- Never discard, reset, overwrite or reformat unrelated user changes.
- Check `git status --short` before editing and before committing.
- Work on a dedicated feature/chore branch, not directly on `main`.
- Do not commit, push, merge, publish an APK or deploy a backend unless explicitly asked.
- Ask before destructive migrations, deleting features/data, changing security/privacy behavior, or introducing a new dependency.
- Never claim a test passed unless it was actually run and its exit status was successful.

## Project commands
Use the commands documented in `README.md`. Common Android checks:
- `./gradlew :app:testDebugUnitTest`
- `./gradlew assembleDebug`
- `./gradlew :app:connectedDebugAndroidTest` (only when a suitable device/emulator is available)

Backend tests, when relevant:
- `cd backend/math_teacher && pytest`

## Completion report
Keep the final report concise:
- Result
- Files changed
- Tests/builds actually run and outcomes
- Known limitations or follow-up
- Suggested commit message
