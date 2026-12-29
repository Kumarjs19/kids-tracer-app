"""Looks over the reading stories of KidsTracer and writes a list for a teacher. It never changes the stories.

    pip install torch transformers openpyxl
    python check.py ../../app/src/main/assets report.xlsx [--grammar DIR] [--meaning DIR]

Two open models from Hugging Face help (both Apache-2.0): altslate/english-grammar-corrector-base for grammar and
sentence-transformers/all-MiniLM-L6-v2 for "does this line answer this question". Phrase breaks and new words are plain rules, because
neither model can judge them. Every method is first tried on mistakes made on purpose, and the report says how many it found.
Nothing here is an approval: the last columns are for the teacher.
"""
import argparse, json, random, re
import torch
from openpyxl import Workbook
from openpyxl.styles import Alignment, Font, PatternFill
from openpyxl.worksheet.datavalidation import DataValidation
from transformers import AutoModel, AutoModelForSeq2SeqLM, AutoTokenizer

GRAMMAR = "altslate/english-grammar-corrector-base"
MEANING = "sentence-transformers/all-MiniLM-L6-v2"
# A group of words that is read in one breath does not stop after one of these.
OPEN = {"a", "an", "the", "my", "his", "her", "its", "in", "on", "at", "to", "of", "with", "by", "for", "and", "but", "is", "are", "was", "has", "can", "it's"}


def bare(t): return re.sub(r"[^a-z0-9' ]", "", t.lower().replace("’", "'")).split()


def breaks(groups):
    """What is odd about the places where a line is broken."""
    out = [f'the break comes after "{g.split()[-1]}", which belongs to the next word' for g in groups[:-1] if bare(g) and bare(g)[-1] in OPEN and not re.search(r"[.!?]$", g)]
    out += [f'"{g}" is long for one breath ({len(g.split())} words)' for g in groups if len(g.split()) > 6]
    return out


class Grammar:
    def __init__(self, where):
        self.tok = AutoTokenizer.from_pretrained(where); self.model = AutoModelForSeq2SeqLM.from_pretrained(where).eval()

    @torch.no_grad()
    def fix(self, texts):
        """The model's version of each text, and how sure it is of it (0 to 1, for each word piece on average)."""
        out = []
        for i in range(0, len(texts), 32):
            x = self.tok(["Fix grammar: " + t for t in texts[i:i + 32]], return_tensors="pt", padding=True)
            y = self.model.generate(**x, num_beams=4, max_new_tokens=96, output_scores=True, return_dict_in_generate=True)
            out += [(self.tok.decode(s, skip_special_tokens=True), float(torch.exp(p))) for s, p in zip(y.sequences, y.sequences_scores)]
        return out


class Meaning:
    def __init__(self, where):
        self.tok = AutoTokenizer.from_pretrained(where); self.model = AutoModel.from_pretrained(where).eval()

    @torch.no_grad()
    def vectors(self, texts):
        x = self.tok(texts, return_tensors="pt", padding=True, truncation=True); h = self.model(**x).last_hidden_state; m = x["attention_mask"].unsqueeze(-1)
        return torch.nn.functional.normalize((h * m).sum(1) / m.sum(1), dim=1)

    def nearest(self, lines, question):
        s = (self.vectors(lines) @ self.vectors([question])[0]).tolist(); return s


def spoil(t, rnd):
    """The same sentence with one mistake that a child could copy, or None."""
    swaps = [(r"\bhas\b", "have"), (r"\bis\b", "are"), (r"\bcan (\w+)", r"can \1s"), (r"\ba (\w)", r"an \1"), (r"\bthe (\w+)", r"\1 the")]
    rnd.shuffle(swaps)
    return next((re.sub(a, b, t, count=1) for a, b in swaps if re.search(a, t)), None)


def main():
    p = argparse.ArgumentParser(); p.add_argument("assets"); p.add_argument("out"); p.add_argument("--grammar", default=GRAMMAR); p.add_argument("--meaning", default=MEANING); a = p.parse_args()
    stories = json.load(open(f"{a.assets}/story_shelf.json", encoding="utf-8"))["passages"]; rnd = random.Random(1); g = Grammar(a.grammar); m = Meaning(a.meaning)
    lessons = set(bare(re.sub(r'[\[\]{}",:-]', " ", open(f"{a.assets}/learning_journeys.json", encoding="utf-8").read())))
    lessons |= {"".join(w[0].split("-")) for l in json.load(open(f"{a.assets}/word_ladder.json", encoding="utf-8"))["levels"] for w in l["words"]}
    rows, tried = [], {}

    def add(s, where, text, groups, issue, suggestion, sure): rows.append([s["id"], s["level"], s["title"], where, text, groups, issue, suggestion, sure])

    # 1. Phrase breaks. The control moves one break by one word.
    lines = [(s, i, l, s["aloud"][i].split(" | ")) for s in stories for i, l in enumerate(s["lines"])]
    split = [x for x in lines if len(x[3]) > 1]
    for s, i, l, gr in lines:
        for issue in breaks(gr): add(s, f"line {i + 1}", l, s["aloud"][i], "Phrase break: " + issue, "", "rule")
    def moved(gr):
        i = rnd.randrange(len(gr) - 1); left, right = gr[i].split(), gr[i + 1].split()
        if len(right) > 1 and (len(left) < 2 or rnd.random() < .5): left.append(right.pop(0))
        elif len(left) > 1: right.insert(0, left.pop())
        else: return None
        return gr[:i] + [" ".join(left), " ".join(right)] + gr[i + 2:]
    bad = [b for b in (moved(x[3]) for x in split) if b]
    tried["Phrase breaks (rule)"] = (len(split), sum(bool(breaks(x[3])) for x in split), len(bad), sum(bool(breaks(b)) for b in bad))
    v = lambda gr: float(min(torch.stack([m.vectors([t])[0] for t in gr]) @ m.vectors([" ".join(gr)])[0]))
    good_v = [v(x[3]) for x in split]; bad_v = [v(b) for b in bad]
    tried["Phrase breaks (MiniLM, tried and not used)"] = f"lowest likeness of a group to its line: {sum(good_v) / len(good_v):.2f} for the real breaks, {sum(bad_v) / len(bad_v):.2f} for the moved ones"

    # 2. Grammar, for everything a child reads or hears.
    texts = [(s, f"line {i + 1}", l) for s, i, l, _ in lines]
    for s in stories:
        texts += [(s, f"picture line {i + 1}", l) for i, l in enumerate(s.get("show", [])) if l not in s["lines"]]
        for n, q in enumerate(s["questions"]): texts += [(s, f"question {n + 1}", q["ask"]), (s, f"why, question {n + 1}", q["because"])]
    differs = lambda t, f: bare(t) != bare(f)
    for (s, where, t), (f, sure) in zip(texts, g.fix([t[2] for t in texts])):
        if differs(t, f): add(s, where, t, "", "Grammar: the model would word it differently", f, round(sure, 2))
    broken = [(t, b) for t, b in ((x[2], spoil(x[2], rnd)) for x in lines) if b]
    fixed = g.fix([b for _, b in broken])
    tried["Grammar (corrector)"] = (len(texts), sum(r[6].startswith("Grammar") for r in rows), len(broken), sum(differs(b, f) for (_, b), (f, _) in zip(broken, fixed)))

    # 3. Is the line that "tells you" the one that fits the question and its answer best?
    n = [0, 0, 0, 0]
    for s in stories:
        for k, q in enumerate(s["questions"]):
            sc = m.nearest(s["lines"], q["ask"] + " " + q["right"]); mine = sc[q["line"]]; best = max(range(len(sc)), key=sc.__getitem__)
            n[0] += 1
            if sc[best] - mine > .1:
                n[1] += 1; add(s, f"question {k + 1} ({q['kind'].lower()})", f"{q['ask']} — {q['right']}", "", f"Meaning: the app points to line {q['line'] + 1}, “{s['lines'][q['line']]}”", f"line {best + 1}, “{s['lines'][best]}”", f"{sc[best]:.2f} against {mine:.2f}")
            other = rnd.choice([i for i in range(len(sc)) if i != q["line"]]); n[2] += 1; n[3] += max(sc) - sc[other] > .1
            if q["right"].lower() in [w.lower() for w in q["wrong"]] or len(set(q["wrong"])) < len(q["wrong"]): add(s, f"question {k + 1}", q["ask"], "", "Two answers are the same", "", "rule")
    tried["Question and its line (MiniLM)"] = tuple(n)

    # 4. Words that no lesson of the app teaches. Easier stories should have none.
    n = 0
    for s in stories:
        new = sorted({w for l in s["lines"] for w in bare(l)} - lessons)
        if new: n += 1; add(s, "words", ", ".join(new), "", "Vocabulary: no lesson has these words", "", "rule")
    tried["Words outside the lessons (rule)"] = (len(stories), n, None, None)

    w = Workbook(); sh = w.active; sh.title = "To look at"; head = ["Story ID", "Level", "Title", "Where", "Original text", "Phrase groups", "Issue", "Suggestion of the model", "How sure", "Teacher's decision", "Teacher's words"]
    sh.append(head); [sh.append(r + ["", ""]) for r in rows]
    al = w.create_sheet("All phrase groups"); al.append(["Story ID", "Level", "Line", "Original text", "Phrase groups", "Flagged", "Teacher's decision", "Teacher's words"])
    for s, i, l, gr in lines: al.append([s["id"], s["level"], i + 1, l, s["aloud"][i], "yes" if breaks(gr) else "", "", ""])
    ab = w.create_sheet("How good are the checks"); ab.append(["Check", "Looked at", "Flagged", "Mistakes made on purpose", "Of those found"])
    for k, t in tried.items(): ab.append([k, *t] if isinstance(t, tuple) else [k, t])
    ab.append([]); ab.append(["Nothing in this file approves a story. All stories stay DRAFT until a teacher decides. The stories in the app were not changed."])
    for x, col, wide in ((sh, "J", [13, 6, 20, 18, 38, 34, 44, 38, 14, 18, 30]), (al, "G", [13, 6, 6, 40, 44, 9, 18, 30]), (ab, None, [44, 12, 12, 24, 14])):
        for c, k in zip("ABCDEFGHIJK", wide): x.column_dimensions[c].width = k
        for c in x[1]: c.font = Font(bold=True, color="FFFFFF"); c.fill = PatternFill("solid", fgColor="37474F")
        for r in x.iter_rows():
            for c in r: c.alignment = Alignment(wrap_text=x is not ab or c.row == 1, vertical="top")
        x.freeze_panes = "A2"
        if col: d = DataValidation(type="list", formula1='"Approve,Edit,Reject,Needs further review"', allow_blank=True); x.add_data_validation(d); d.add(f"{col}2:{col}{max(2, x.max_row)}")
    w.save(a.out)
    for k, t in tried.items(): print(k, t)
    print(len(lines), "lines,", len(split), "with breaks,", sum(len(x[3]) for x in lines), "groups")
    for r in rows: print(r)


if __name__ == "__main__": main()
