# Kids Tracer

An Android learning app for children aged 5-8 (Kotlin, Jetpack Compose; English, and first lessons in Kannada).

## What works today
| Feature | Where | Notes |
|---|---|---|
| **New words, colouring, projects, plans** | `features/learning` | 181 words on six levels that adapt or can be set to easy, medium or hard; pictures to colour by shape or sum; craft projects with a photo kept on the phone; a lesson plan for KG, Grade 1 or Grade 2 that a teacher can change. All DRAFT, not checked against any syllabus. |
| **Writing journey** | `features/worksheet` | Seven stages: lines, curves, letters, letters together, words, sentences on ruled lines, and writing without a model. A stroke drawn the wrong way does not count and shows an arrow; "Show me" writes the letter; a letter that was hard comes back after 1, 3, 7 and 21 days. Rules, no AI. |
| **Worksheets and tracing** | `features/worksheet` | Build any sheet from typed letters, words or numbers (`A-Z`, `CAT, dog`, `1-20`) or joined-up cursive words, sentences or sums, preview it, print or save as PDF, or trace it on screen. See [docs/WORKSHEETS.md](docs/WORKSHEETS.md). |
| **Guided lessons** | `features/learning` | Letters, listening games (rhymes, claps, first and last sounds, at two levels), letter sounds, 12 first words, ten short sentences, five little stories made from those words, then 16 more words, word chains that change one letter at a time (cat, hat, bat, bag, bug), ten more sentences and six longer stories, 15 little words such as "the", and 16 new words that the voice does not say before the child has read them. In a story each word lights up as it is read aloud, on Android 8 or newer with a voice that reports its words, and a tapped word is said. Every day has a plan of three lessons (remember, something new, a game), and then the app says it is enough. There are also numbers 1 to 20 with ten frames and an abacus, parts of a number, and a number line, adding and taking away up to 20 (dots first, then a story, then signs), making ten, counting in 2s, 5s and 10s, and odd and even. A shapes journey is about shapes, corners, size, weight and time. A first science journey sorts living things, animals and food into groups and says why. A short check finds each child's starting place, "Show what you know" asks about words, sentences, sums and pictures no lesson has, and the next lesson is chosen by simple rules that the dashboard explains. Results are kept per skill, and the dashboard says what the mistakes have in common and offers up to three short activities to do at home without the phone; an interrupted lesson carries on. Lessons use the phone's voice, which says whole words. Single letter sounds are only ever real recordings, made in the parent dashboard and used once an adult switches them on there; none come with the app. All content is a draft until a teacher approves it. |
| **More lessons** | `features/learning` | Listening stories, my body, clean and safe, weather and seasons, what things are made of, our country India, days and months, animals, fruit and seeds, how a plant grows, the solar system, area, word meanings, first grammar, zero and the signs < > =, halves and quarters, first algebra and geometry. All DRAFT. |
| **Kannada** | `features/learning` | Letters, words, numbers, days and months, with a computer voice that comes with the app and listening that works without internet. All DRAFT; stroke order is not taught. |
| **Assignments** | `features/accounts` | A teacher gives sheets to a grade or to single children on this phone, checks what comes back, gives stars and a comment, and shares papers as PDF. |
| **Maths quiz (voice)** | `features/arithmetic` | Add, subtract, multiply, divide at 3 levels. The app asks aloud in English or Kannada; answer by voice or the on-screen keypad. Questions are plain integer maths, always whole answers. |
| **Abacus** | `features/abacus` | Counting frame (tens and ones) and soroban; play, "make this number" and "read this number". |
| **Teacher / parent dashboard** | `features/progress` | PIN-protected, on this phone only: per-child sessions, streak, tracing practised, quiz accuracy per operation, what needs practice, progress week by week, shareable text report. Several children supported. |
| **Saved data, backup and restore** | `features/backup` | Everything saved has a second copy on the phone. A damaged list is put aside, repaired from that copy, and the grown-up is told. A grown-up can save one backup file and restore it, after a warning that names every child whose data would be replaced. The PIN is never in it. The file is not encrypted. |
| **Maths Teacher (AI)** | `features/mathteacher` + `backend/math_teacher` | Child asks a sum aloud in English or Kannada. A server validates every answer with real arithmetic. Parent PIN and daily limit. See [backend README](backend/math_teacher/README.md). |
| **Voice quiz pilot** | `features/voice` | Experiment for Kannada/English speech recognition. See [docs/voice-pilot-test-sheet.md](docs/voice-pilot-test-sheet.md). |

Not built yet: Kannada stroke data (waiting for a teacher to confirm stroke order), accounts for several phones, approval of the lessons by a teacher, recorded English letter sounds.

## Build
- Android Studio (current), JDK 17, Android SDK 36. The app runs on Android 7 (API 24) and later. Open the folder and run the `app` configuration.
- Or let GitHub Actions build it: Actions -> latest run -> artifact `kids-tracer-debug-apk`.
- Gradle 8.11.1 comes with the project through `./gradlew` (Windows: `gradlew.bat`).
- Tests: `./gradlew :app:testDebugUnitTest`, screen tests on a device or emulator with `./gradlew :app:connectedDebugAndroidTest`, and, for the backend, `cd backend/math_teacher && pytest`.

## Layout
```
app/src/main/java/com/example/kidstracer/
  MainActivity.kt            home page and the way between the screens
  features/worksheet/        stroke data, assignment parser, sheet planner, renderer, tracing
  features/arithmetic/       maths quiz engine, voice/keypad quiz screen
  features/abacus/           abacus model and screen
  features/accounts/         classes, assignments, reviews, messages on this phone
  features/progress/         students, records, summaries, dashboard
  features/mathteacher/      AI maths teacher client, answer validator, parent controls
  features/voice/            speech pilot
  ui/art/                    our own drawings as shapes: Tutu the owl, scenery, story pictures
app/src/main/assets/kidstracer_stroke_data.json   English A-Z, a-z, 0-9 stroke paths (v1.2.0)
backend/math_teacher/        FastAPI service (keeps API keys off the phone)
```

## Rules we follow
- The phone's voice is never asked for a single letter sound; it would say "buh".
- A child's voice stays on the phone. The phone's speech app, which may use the internet, listens only after a grown-up has switched it on behind the PIN.
- What the maths quiz hears is not kept unless a parent turns the voice log on.
- API keys live on the backend only, never in the APK.
- Maths answers are computed by code and rechecked in the app; the AI never has the final say.
- Kannada stroke order is never guessed; it comes from a teacher-verified review sheet.
