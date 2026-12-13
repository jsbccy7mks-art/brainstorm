#!/usr/bin/env python3
"""Checks every question pack: layout, duplicates, length for young players and picture names.

Exits with an error when something is wrong, so a bad pack can never be released.
"""
import glob
import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
PACKS = os.path.join(ROOT, "app/src/main/assets/questions")
DRAWABLE = os.path.join(ROOT, "app/src/main/res/drawable")

CATEGORIES = {"general", "animals", "colours", "science", "maths", "geography", "history", "screen", "music", "gaming",
              "sports", "football", "food", "tech", "logic", "space", "books", "landmarks", "everyday", "christmas",
              "halloween"}
CHALLENGES = {"truefalse", "odd", "memory", "year", "numbers", "riddle", "pattern", "closest", "next", "hidden"}
MAX_QUESTION = {0: 72, 1: 95}
MAX_OPTION = {0: 22, 1: 28}


def art_names():
    return {f[4:-4] for f in os.listdir(DRAWABLE) if f.startswith("art_") and f.endswith(".xml")}


def check_image(spec, arts, where, errors):
    parts = spec.split(":")
    kind = parts[0]
    try:
        if kind == "count":
            assert parts[1] in arts and 1 <= int(parts[2]) <= 20
        elif kind in ("zoom", "sil"):
            assert parts[1] in arts
        elif kind == "seq":
            items = parts[1].split(",")
            assert items[-1] == "?" and all(i in arts for i in items[:-1]) and 3 <= len(items) <= 10
        elif kind == "clock":
            assert 1 <= int(parts[1]) <= 12 and 0 <= int(parts[2]) < 60
        elif kind == "spot":
            assert parts[1] in arts and parts[2] in arts and 3 <= int(parts[3]) <= 10 and 0 <= int(parts[4]) <= 2
        else:
            assert spec in arts
    except (AssertionError, IndexError, ValueError):
        errors.append(f"{where}: bad picture '{spec}'")


def plain(answer):
    """An answer as the game compares it: emoji and capitals make no difference."""
    kept = "".join(c for c in answer.casefold() if c.isalnum() or c in "+-−×÷=?%.:/£<>°²³½¼¾ ")
    # "The Milky Way" and "Milky Way" are the same answer.
    return re.sub(r"^(the|a|an) ", "", " ".join(kept.split()))


def numbers(text):
    return sorted(re.findall(r"\d+", text))


def words(text):
    return set(re.findall(r"[a-z0-9]+", text.lower()))


def main():
    arts = art_names()
    errors, seen, everything = [], {}, []
    for path in sorted(glob.glob(os.path.join(PACKS, "*.txt"))):
        name = os.path.basename(path)
        category = band = None
        explained = True
        for number, raw in enumerate(open(path, encoding="utf-8"), 1):
            line = raw.strip()
            where = f"{name}:{number}"
            # Questions brought in from a public bank carry no explanation.
            if line == "# no explanations":
                explained = False
            if not line or line.startswith("#") or line.startswith("!"):
                continue
            if line.startswith("@ "):
                _, category, band_text, *challenge = line.split()
                band = int(band_text)
                if category not in CATEGORIES or not 0 <= band <= 5 or any(c not in CHALLENGES for c in challenge):
                    errors.append(f"{where}: unknown category or age band")
                continue
            parts = [p.strip() for p in line.split("|")]
            if len(parts) < 4 or category is None or parts[0] not in ("1", "2", "3"):
                errors.append(f"{where}: cannot read this line")
                continue
            _, text, right, wrong = parts[:4]
            explanation = parts[4] if len(parts) > 4 else ""
            image = parts[5] if len(parts) > 5 else ""
            options = [right] + [w.strip() for w in wrong.split(";")]
            if len(options) < 4 and sorted(options) != ["False", "True"] and len(options) != 3:
                errors.append(f"{where}: needs three wrong answers")
            labels = [o.split("=", 1)[1] if o.startswith("@") else o for o in options]
            if len({x.casefold() for x in labels}) != len(labels):
                errors.append(f"{where}: two answers are the same")
            for o in options:
                if o.startswith("@"):
                    check_image(o[1:].split("=")[0], arts, where, errors)
            if image:
                check_image(image, arts, where, errors)
            if explained and not explanation:
                errors.append(f"{where}: no explanation")
            if len(text) > MAX_QUESTION.get(band, 140):
                errors.append(f"{where}: question too long for this age ({len(text)})")
            for x in labels:
                if len(x) > MAX_OPTION.get(band, 36):
                    errors.append(f"{where}: answer too long for this age: {x}")
            key = (" ".join(sorted(words(text))), plain(labels[0]), image)
            if key in seen:
                errors.append(f"{where}: repeats {seen[key]}")
            seen[key] = where
            everything.append((where, words(text), plain(labels[0]), image, text, category))

    by_answer = {}
    for q in everything:
        by_answer.setdefault(q[2], []).append(q)
    for group in by_answer.values():
        for i, a in enumerate(group):
            for b in group[i + 1:]:
                if a[3] or b[3]:
                    continue
                # Different years or different sums make different questions, however alike the wording.
                if numbers(a[4]) != numbers(b[4]):
                    continue
                overlap = len(a[1] & b[1]) / max(1, len(a[1] | b[1]))
                if overlap >= 0.75:
                    errors.append(f"{a[0]} and {b[0]} look alike: '{a[4]}' / '{b[4]}'")

    for e in errors:
        print(e)
    print(f"{len(everything)} questions checked, {len(errors)} problems")
    sys.exit(1 if errors else 0)


if __name__ == "__main__":
    main()
