#!/usr/bin/env python3
"""Fetch the 200 ExerciseDB exercises once and write core/database/src/main/assets/exercises.json.

Costs ~208 RapidAPI requests (8 list pages + 200 details) of the 2,000/month free quota.
Detail responses are cached in .exercise-cache/ so a re-run only fetches what's missing.

Usage:  python scripts/sync_exercises.py [--secrets ../gymbuddy-secrets/secrets.properties]
The key is read from secrets.properties (EXERCISEDB_API_KEY) or the EXERCISEDB_API_KEY env var.
"""
import argparse, json, os, pathlib, sys, time, urllib.request

HOST = "edb-with-videos-and-images-by-ascendapi.p.rapidapi.com"
BASE = f"https://{HOST}/api/v1"
ROOT = pathlib.Path(__file__).resolve().parent.parent
OUT = ROOT / "core/database/src/main/assets/exercises.json"
CACHE = ROOT / ".exercise-cache"
QUOTA_STOP = 500  # never let the sync push remaining monthly requests below this


def key_from(secrets):
    if os.environ.get("EXERCISEDB_API_KEY"):
        return os.environ["EXERCISEDB_API_KEY"]
    for line in pathlib.Path(secrets).read_text().splitlines():
        if line.startswith("EXERCISEDB_API_KEY="):
            return line.split("=", 1)[1].strip()
    sys.exit("EXERCISEDB_API_KEY not found")


def get(path, key):
    req = urllib.request.Request(f"{BASE}{path}", headers={"x-rapidapi-host": HOST, "x-rapidapi-key": key})
    with urllib.request.urlopen(req, timeout=30) as r:
        remaining = int(r.headers.get("X-RateLimit-Requests-Remaining", "9999"))
        if remaining < QUOTA_STOP:
            sys.exit(f"Stopping: only {remaining} requests left this month")
        return json.load(r)


def category(d):
    """Our MET category: compound / isolation / bodyweight / cardio / mobility."""
    etype = (d.get("exerciseType") or "").upper()
    equip = {e.upper() for e in d.get("equipments", [])}
    muscles = len(d.get("targetMuscles", [])) + len(d.get("secondaryMuscles", []))
    if etype in ("CARDIO", "PLYOMETRICS"):
        return "cardio"
    if etype in ("STRETCHING", "MOBILITY", "YOGA"):
        return "mobility"
    if equip <= {"BODY WEIGHT"}:
        return "bodyweight"
    return "compound" if muscles >= 5 else "isolation"


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--secrets", default=str(ROOT.parent / "gymbuddy-secrets/secrets.properties"))
    key = key_from(ap.parse_args().secrets)
    CACHE.mkdir(exist_ok=True)

    ids, cursor = [], None
    while True:
        page = get("/exercises?limit=25" + (f"&after={cursor}" if cursor else ""), key)
        ids += [e["exerciseId"] for e in page["data"]]
        meta = page["meta"]
        if not meta.get("hasNextPage"):
            break
        cursor = meta["nextCursor"]
    ids = list(dict.fromkeys(ids))
    print(f"{len(ids)} exercises listed")

    out = []
    for i, ex_id in enumerate(ids, 1):
        f = CACHE / f"{ex_id}.json"
        if not f.exists():
            f.write_text(json.dumps(get(f"/exercises/{ex_id}", key)))
            time.sleep(0.25)
        d = json.loads(f.read_text())
        d = d.get("data", d)
        imgs = d.get("imageUrls") or {}
        out.append({
            "id": d["exerciseId"],
            "name": d["name"].strip(),
            "imageUrl": imgs.get("480p") or d.get("imageUrl"),
            "imageUrlHd": imgs.get("720p"),
            "videoUrl": d.get("videoUrl"),
            "bodyParts": d.get("bodyParts", []),
            "equipments": d.get("equipments", []),
            "type": d.get("exerciseType"),
            "targetMuscles": d.get("targetMuscles", []),
            "secondaryMuscles": d.get("secondaryMuscles", []),
            "overview": d.get("overview"),
            "instructions": d.get("instructions", []),
            "tips": d.get("exerciseTips", []),
            "related": d.get("relatedExerciseIds", []),
            "category": category(d),
        })
        if i % 25 == 0:
            print(f"  {i}/{len(ids)}")

    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text(json.dumps(sorted(out, key=lambda e: e["name"].lower()), ensure_ascii=False, indent=1), encoding="utf-8")
    print(f"Wrote {len(out)} exercises to {OUT.relative_to(ROOT)}")


if __name__ == "__main__":
    main()
