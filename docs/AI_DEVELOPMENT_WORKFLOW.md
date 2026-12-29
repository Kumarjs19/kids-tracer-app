# KidsTracer — Three-AI Development Workflow

## Roles
- **ChatGPT Go:** product planning, task specifications, acceptance criteria, independent diff/QA review and documentation drafts. It is not the primary code editor.
- **Claude Desktop:** the single primary agent allowed to edit the local project and run builds/tests for a given task.
- **GitHub Copilot Free:** IDE autocomplete and small, local coding assistance. Do not run a second agent that edits the same files while Claude is working.
- **GitHub:** source of truth, branch history, review and rollback.

## Golden rule
Only one code-writing agent at a time. Do not let Claude and Copilot agent mode modify the same working tree concurrently.

## Task lifecycle
1. ChatGPT prepares a bounded task brief: problem, scope, relevant files (if known), acceptance criteria and tests.
2. On the laptop, check `git status --short`. Preserve any uncommitted user work.
3. Create a task branch from an up-to-date `main`, e.g. `feature/short-task-name` or `fix/short-bug-name`.
4. Give Claude the task brief. Claude reads `CLAUDE.md` and `CURRENT_STATUS.md`, inspects only relevant files, implements and runs targeted checks.
5. Claude reviews `git diff --check`, `git diff --stat` and the actual diff. It must not commit or push unless explicitly authorized.
6. Use Copilot for small follow-up edits only after Claude has stopped editing.
7. Share the diff and test output with ChatGPT for independent review. ChatGPT reports actionable findings; it should not duplicate the implementation.
8. Ask Claude to fix only confirmed findings and rerun affected tests.
9. Commit the verified task on its branch, push and open a PR. Review before merging to main.
10. Update `CURRENT_STATUS.md` only when verified project status, pending work or known issues change.

## Task brief template
```text
Objective:
User problem:
In scope:
Out of scope:
Acceptance criteria:
Relevant files (if known):
Tests to run:
Risk / data / privacy considerations:
Stop condition:
```

## Token-efficiency practices
- One task per Claude session; start a fresh session for unrelated work.
- Avoid asking Claude to re-explain the whole repository.
- Keep durable project facts in CLAUDE.md and CURRENT_STATUS.md.
- Give Claude exact error messages and relevant stack-trace sections, not huge successful logs.
- Ask for summaries rather than full-file dumps.
- Do not request full repository audits for routine feature work.
- Use targeted tests first; run full suites at integration/release checkpoints.
- Avoid unnecessary subagents, repeated context loading and broad refactors.
- Prefer a single concise implementation report.

## Branch and checkpoint conventions
- `feature/<short-name>` — new feature.
- `fix/<short-name>` — defect fix.
- `chore/<short-name>` — tooling/docs/maintenance.
- Keep commits small and descriptive.
- Never force-push shared branches or reset away uncommitted work.
- Never merge without reviewing the diff and CI/test result.

## Suggested local command sequence
```bash
git status --short
git switch main
git pull --ff-only
git switch -c feature/short-task-name

# After implementation
git diff --check
git diff --stat
./gradlew :app:testDebugUnitTest
./gradlew assembleDebug

# After reviewing the diff and tests
git status --short
git add <only-reviewed-files>
git commit -m "feat: describe the change"
git push -u origin feature/short-task-name
```

Run only commands relevant to the task. Use the repository's actual wrapper and platform conventions; on Windows PowerShell, use `.\gradlew.bat` if needed.

## Release gate
Before merging/releasing:
- Acceptance criteria are met.
- Relevant unit and UI tests pass.
- No unexplained build failures.
- Diff contains no secrets or unrelated changes.
- Offline behavior and existing handwriting journeys are not regressed.
- Child privacy, parent controls and data integrity are preserved.
- Educational claims/content are not presented as teacher-approved unless verified.
