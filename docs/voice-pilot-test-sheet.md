# Kannada voice feasibility: test sheet

Goal: decide whether voice answers work reliably enough for children to build on.
Fill in the pass marks you agree BEFORE testing; don't adjust them afterwards.

| Measure | Pass mark (suggested) |
|---|---|
| Correct recognition, English, child answers | >= 85% |
| Correct recognition, Kannada, child answers | >= 80% |
| Median recognition latency | <= 2000 ms |
| Child can use mic button without help | yes |

## Setup
- Phones: ____ (note maker/model; the CSV records it too)
- Install the Kannada text-to-speech voice and the Google speech pack (Settings > Languages > Speech)
- Tester(s): speaker tags such as "child A age 5", "adult"
- Run each condition with 20 questions:

| # | Language | Prefer on-device | Speaker | Environment | Phone |
|---|---|---|---|---|---|
| 1 | English | off | adult | quiet | |
| 2 | English | off | child | quiet | |
| 3 | Kannada | off | adult | quiet | |
| 4 | Kannada | off | child | quiet | |
| 5 | Kannada | on  | child | quiet | |
| 6 | Kannada | off | child | TV/noise | |
| 7 | Kannada, answer in Kannada word vs digit | off | child | quiet | |

## Observe by hand
- Does Kannada TTS sound understandable to the child?
- Does the child hesitate at the mic button or at the red "listening" state?
- Are errors "heard wrong" or "heard nothing"? (error codes 7 = no match, 6 = no speech, 12/13 = language not supported)
- Do children answer with words, digits, or full sentences?

## Decision
Proceed to AI tutor only if Kannada passes on at least two different phones. Otherwise: keep voice to English plus pre-recorded Kannada audio, and revisit.

## Running the pilot
Open the project in Android Studio and run `app` on a real phone. The launcher activity opens the voice pilot directly.
Allow the microphone when asked, then use Export CSV to share results.
