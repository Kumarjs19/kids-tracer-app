# Google Play: data safety answers (DRAFT)

Checked against the code on 29 December 2026. Google's definitions: [Data safety](https://support.google.com/googleplay/android-developer/answer/10787469). *Collected* means sent off the phone by the app or a library in it. *Shared* also covers giving data to another app on the same phone. The policy text is in [PRIVACY_POLICY.md](PRIVACY_POLICY.md).

## Two decisions change the answers
1. **May speech go online?** (Kumar is deciding.) Today it can, so column A is the honest one.
2. **Does the first version have a maths server?** Today the release build has only a placeholder address, so the AI Maths Teacher cannot answer.

| | A: as the app is now, with a maths server | B: speech only on the phone, no maths server |
|---|---|---|
| Does the app collect or share user data? | Yes | No |
| Voice or sound recordings | Collected and shared; optional; for app functionality | Not collected |
| Other user-generated content (the text of a maths question) | Collected; optional; for app functionality | Not collected |
| Device or other IDs (the random installation number) | Collected; needed for the AI Maths Teacher; for app functionality | Not collected |
| Is everything encrypted on its way? | Only "Yes" if the server uses https, and we cannot check the phone's speech app | Not asked |
| Can people ask for deletion? | Yes, in the app; a contact address is needed for the server | Not asked |

**B needs work in the app first**: use only the recogniser on the phone itself and offer touch where there is none, in the lessons, the maths quiz and the voice test; and take out the AI Maths Teacher and the internet permission. Column B must not be entered before that is done.

Why A is strict about voice:
- The app never sees the sound. It asks the phone's speech app to listen. Google counts handing data to another app as sharing. There is an exception for something a user starts and expects, but a child of 5 cannot be assumed to expect it.
- "Processed ephemerally" is left unticked, because nobody here can promise what another company's speech app keeps.

## Where it is in the code

| What | Leaves the phone? | Where |
|---|---|---|
| Lessons by voice | Can. The phone's own recogniser is tried first (Android 12 and later), then the speech app with a wish to stay offline | `SpeechRecognizerManager.listen`, `LessonVoice` (`preferOffline = true`) |
| Maths quiz by voice | Can. No wish to stay offline | `ArithmeticQuizViewModel` (`preferOffline = false`) |
| AI Maths Teacher, voice | Can. No wish to stay offline | `MathTeacherViewModel` (`preferOffline = false`) |
| AI Maths Teacher, question | Yes: text, language, last sum, random installation number | `MathTeacherApi.ask`; `backend/math_teacher` |
| The same, to OpenAI | Only if the server has a key: question, language and sum, without the installation number | `backend/math_teacher/app/llm.py` |
| Voice test | Can. A switch asks for offline | `VoiceQuizViewModel` |
| Kannada word said aloud | No. Listened to in memory by a model in the app | `KannadaListener`; ONNX Runtime 1.22.0 asks for no permission |
| Reading aloud | Can, if the phone's chosen voice is an online one | `TtsManager` |
| Name, grade, school, e-mail, results, writing, drawings, photos | Only by Share or Print | `SharedPrefsStore`, `CraftPhotos`, `WorkPdf`, `SheetPrintAdapter` |
| Text the maths quiz heard | Only by Share. Off until a parent turns it on | `VoiceAttemptLog` |
| Notices about assignments | No. Shown on the same phone | `PhoneNotices` |
| Advertising ID, location, contacts, crash reports | The app has none of these | `AndroidManifest.xml`, `tools/release_check` |

## Target audience and Families
- Age groups: 5 and under, and 6 to 8, if the lessons are meant for ages 5 to 8. The [Families policy](https://support.google.com/googleplay/android-developer/answer/9893335) then applies.
- Ads: none. Purchases: none. The app has no advertising ID permission and no location permission, which that policy forbids for apps only for children.

## Open before release
- [ ] The two decisions above.
- [ ] A grown-up step before a child first uses the microphone. Today a child can tap the button and answer Android's question alone. India's rules on a parent's consent need a lawyer's reading.
- [ ] The app's own words about privacy. The parent dashboard already says that speech may use the internet, but the maths quiz and the AI Maths Teacher do not say it where a child or parent starts them.
- [ ] Name, address, e-mail and a public web page for the policy, and a link to it inside the app.
- [ ] If the maths server is used: who runs it, where, what its web server writes down (internet addresses), and an agreement with OpenAI that fits children's data.
