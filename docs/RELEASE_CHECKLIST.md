# Definition of done, and the release checklist

A change is done when every line of the first list is true. A release needs both lists.

## Every change
- [ ] Unit tests, screen tests and server tests pass on GitHub (automatic).
- [ ] The release check finds nothing new (automatic: `tools/release_check`).
- [ ] New logic has a test that fails without it.
- [ ] Turning the phone, making the window smaller and coming back after Android closed the app lose no work.
- [ ] Works without internet, or says plainly what needs it.
- [ ] Writing works with a resting hand, a pen, and two fingers to zoom.
- [ ] The next step is on the screen at 360 x 640 dp. Buttons are at least 48 dp high. Large text still works.
- [ ] Nothing about a child leaves the phone without a grown-up choosing it, and "Remove student" removes it (`ChildDataTest`).
- [ ] Someone else's work has its licence and credit in the app.
- [ ] New lessons stay DRAFT until a teacher has approved them.
- [ ] It helps a child learn. No ads, no lost streaks, no countdown, no blame.

## A release on Google Play
- [ ] `tools/release_check/known.txt` is empty.
- [ ] A final app ID and a release key that is kept safe. Neither can be changed later.
- [ ] A privacy policy on a public page, the data safety form, and the Families questions. Drafts: `docs/PRIVACY_POLICY.md` and `docs/DATA_SAFETY.md`.
- [ ] A real server address, or no server features.
- [ ] Tried on a small phone, a tablet, the oldest supported Android and the newest one.
- [ ] A teacher has approved the lessons that are shown as approved.
- [ ] Children of the right age have used it with a parent there.
- [ ] The store text says only what was measured.
