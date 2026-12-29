# Worksheets and custom assignments

Home → **Worksheets & tracing**. Everything is generated on the phone from
`app/src/main/assets/kidstracer_stroke_data.json` (schema 1.2.0, English A–Z, a–z, 0–9).

## Making an ad-hoc assignment
Type into "Letters, words or numbers" (separate with spaces, commas or new lines):

| Type this            | You get                                  |
|----------------------|------------------------------------------|
| `A-Z` / `a-z`        | every letter in the range                |
| `1-20`, `0-9`        | every number in the range (max 100)      |
| `CAT, dog, sun`      | one practice block per word              |
| `b d p q`            | any letters in any order (look-alikes)   |
| `Aman 5 Riya 7`      | names and numbers mixed                  |
| `#cursive:aeim`      | single cursive letters                   |
| `#cursive-words:cat+sun` | words in joined-up cursive           |

**Cursive words and letters** opens a box for the words, so nobody has to type the `#` form. The small letters of a
word are one line, the dots and crosses come after it, and a capital stands in front without joining.

Options: how many times each item is traced on screen (parent/teacher sets 1-10), letter style (as typed / ABC / abc / Abc / Aa pairs), 4-line or 3-line ruling,
trace rows, blank rows, picture word ("A for Apple"), name and date line.
**Save this assignment** keeps it under its title in *My assignments*.

Each item becomes: 1 model row (numbered start dots and red arrows, first copy) → N grey
trace rows → M blank rows. An item's rows are never split across pages.

## Output
- **Print or save as PDF** – Android's print dialog (choose "Save as PDF"). The layout is
  recomputed for the paper size picked, so what you preview is what prints.
- **Trace on screen** – finger tracing; strokes must be drawn in the right order and direction.

## Limits (by design)
- Only A–Z, a–z, 0–9. Kannada is rejected with a message until the teacher-verified stroke
  JSON exists (do not guess Kannada stroke order).
- Max 60 items per sheet, words up to 12 characters, no spaces inside a word.

## Code map (`features/worksheet`)
- `data/` – path parser (`M L C`), glyph + stroke model, JSON loader, `JoinedWord` (cursive letters → one joined word).
- `engine/` – `AssignmentParser` (text → items), `SheetPlanner` (pure layout), `StrokeProgress`
  (tracing checker), `AssignmentStore` (saved assignments).
- `ui/` – `SheetRenderer` (one Canvas renderer for preview and PDF), `SheetPrintAdapter`,
  `WorksheetScreen`, `TracingScreen`.
