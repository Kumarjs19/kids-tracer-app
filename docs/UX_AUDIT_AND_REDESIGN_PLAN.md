# UX audit and redesign plan (APK 8 review)

Source of the brief: the product and UX review of APK 8 that the project owner pasted. Its scores (5.5/10 overall) were made from the packaged APK, not from running the app, so treat them as a direction and not as a measurement. This document is based on the source code. **Nothing here has been tested with children, and no screen has been looked at on a real phone by the developer of this change.**

## 1. Audit (from source)
**Screens (`Screen` enum in `MainActivity.kt`):** Home, Learn (journey list, lesson), Worksheets (builder, tracing, full-page paper writing), Free trace (picture/PDF/camera), Maths voice quiz, Abacus, Maths Teacher (AI), My assignments, Teacher desk, Parent dashboard, Voice test (pilot). Navigation is one `rememberSaveable` enum with a back handler to Home: no back stack, no deep links.

**Design system before this change:** none. The app used the default Material 3 theme; colours were set per screen (for example orange `0xFFE65100` for wrong answers, red `0xFFD32F2F` on the mic). Home was a flat list of 10 equal buttons, which fails the brief's "one obvious next action".

**Tracing and gestures:**
- `TracingScreen` (guided tracing): one-finger drag only. No zoom or pan.
- `PaperTraceScreen` (full page): pinch zoom and pan exist, but as a mode switch (Pen versus Zoom). In Pen mode a drag draws, so a two-finger gesture can start a stroke from the first finger. The brief's rule "two-finger gestures must never draw" is **not met yet**.
- No stroke animation or direction indicator on the guide in lessons beyond the existing arrows and start dot; no double-tap reset.

**Voice:** push-to-talk, shared `LessonVoice`, replay and slow buttons in lessons. The older quizzes use their own screens and styles.

**Build and tests:** CI green at `8dbde47`. 135 local tests (pure Kotlin) pass; there are no Compose UI, gesture, navigation or rotation tests yet.

## 2. What this change does (stage 1, uncommitted)
Incremental, with no change to learning logic or scoring.
- **Design tokens** (`ui/DesignTokens.kt`, pure Kotlin, unit-tested): ivory background, slate text, coral actions, yellow/green/blue/purple per subject, a 56 dp minimum touch target, and a WCAG contrast function.
- **Contrast decision:** the suggested coral `#FF8B62` with slate text measures 4.27:1 (below 4.5), and white text on coral about 2.3:1. Coral is therefore `#FF9570` (4.58:1) with slate text. Tests check every text and background pair in the palette.
- **Reusable components** (`ui/KidsTheme.kt`): `KidsTheme`, `PrimaryActionButton`, `SubjectCard` (with an honest "Coming soon" state), `LessonStageIndicator` (numbers and names, not colour alone), `MascotFeedback` (one short, non-blocking bounce), `StarRow`, `SoftCard`.
- **Home:** greeting, mascot, a large "Continue learning" button, four subject cards (Reading, Maths, Science "coming soon", Creativity), then secondary and grown-up sections. Every previous destination is still reachable.
- **Lessons:** stage indicator replaces the plain progress bar; wrong answers say "Good try! Let's look again." in warm amber instead of orange warning text; correct answers show the mascot and praise; the finish screen shows 1 to 3 stars. Effort always earns at least one star; stars never depend on speed.

## 3. Not done yet (next stages)
1. **Tracing canvas:** two-finger pinch and pan that cannot create strokes, 1x to 3x clamp, reset, double-tap reset, in the guided tracing screen too. Needs a pointer-count-aware input layer; this is the riskiest piece and needs testing on a real phone.
2. **Rewards:** stickers, badges, confetti at journey completion, reward persistence, sound.
3. **Parent experience:** child selector, per-subject progress, recommended next activity, screen-time controls.
4. **Dark theme** (needs its own contrast checks), tablet and rotation layouts, accessibility checks with TalkBack.
5. **Compose UI and gesture tests.** Only CI compiles the Compose files; there are no instrumented tests.
6. **Content** (the review's biggest gap): phonics, blending, simple words, numbers beyond 10, science. Animations cannot replace this. Kannada waits for an educator.
7. **Usability test:** the review's target (4 of 5 children start and finish a short lesson with little help) is a goal, not a result.

## 4. Stage 2: zoom, full screen, orientation, cursive picker (uncommitted)
- **Two-finger zoom and pan** (`PinchDraw.kt`, `ViewTransform.kt`): one finger draws; two fingers only zoom and slide. A stroke starts only after the finger moves past the touch slop. If a second finger lands during a stroke, the stroke is cancelled and discarded (paper: `Sketch.cancelStroke`; guided tracing: `StrokeProgress.rollback` and `AttemptRecorder.cancelCurrent`), and the gesture stays a pinch until every finger is lifted. Double-tap fits the page. The paper page zooms 1x to 4x, the guided letter 1x to 3x, with pan clamped so the content cannot be lost. Guided tracing also has 🔍－, Fit and 🔍＋ buttons for children who struggle with pinching.
- **Full screen** on the writing page hides the system bars and the headings; a swipe from the screen edge shows them briefly. They are always restored when leaving.
- **Landscape:** the writing page puts its tools in a side panel so the page uses the whole height; the guided letter box is capped at 520 dp wide.
- **Cursive letter picker:** "Choose cursive letters" on the worksheet builder. Tap capitals and small letters; the sheet shows only those. The same selection can be typed as `#cursive:aeim` or `#cursive:A-F`.
- **Tested** (pure Kotlin): zoom keeps the point under the fingers still, limits, clamping, round-trip coordinates, cancelled strokes leave no phantom stroke or undo step, rollback of a partial drag, cursive picking and its warnings. **Not tested:** the gesture code itself (needs a real device or instrumented tests), palm touches, and rotation on a phone.
