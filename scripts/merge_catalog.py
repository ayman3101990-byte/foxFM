#!/usr/bin/env python3
# Merge Quran stations from the public gist into the Fox FM radio catalog and write catalog.new.json
import json, re, sys, urllib.request

GIST = "https://gist.githubusercontent.com/mohamedelhefni/0da87e67df99ecd5aeab109897094433/raw/QuranStations.js"
BASE = "https://pub-bed5fe4f815d43409a7a80e9acdfe89c.r2.dev/catalog.json"
MAX_ENTRIES = 400
NEW_REVISION = 1797800000000
ID_RE = re.compile(r"^[a-z0-9-]{1,48}$")
HOST_BAD = re.compile(r"\.(local|localhost|internal|test|invalid|example)$")
RANK = {"قراء": 0, "روايات": 1, "تفسير": 2, "فتاوى": 3, "أذكار": 4, "ترجمة": 5, "السيرة النبوية": 6}

def valid_link(s):
    if not isinstance(s, str) or len(s) > 768 or not s.startswith("https://"): return False
    if any(c in s for c in "?#\\") or any(c.isspace() for c in s): return False
    m = re.match(r"^https://([^/]+)", s)
    if not m: return False
    host = m.group(1)
    if "@" in host: return False
    host = host.split(":")[0].lower()
    if not re.match(r"^[a-z0-9.-]+$", host): return False
    if "." not in host or host.endswith(".") or re.match(r"^[0-9.]+$", host): return False
    if host == "vulpfm.cc" or host.endswith(".vulpfm.cc") or HOST_BAD.search(host): return False
    return True

def valid_name(s):
    if not isinstance(s, str): return False
    if not s.strip() or len(s) > 80: return False
    if any(ord(c) < 32 or ord(c) == 127 for c in s): return False
    return True

def parse_gist(text):
    out = []
    for m in re.finditer(r"\{([^{}]*)\}", text, re.S):
        block = m.group(1)
        fields = dict(re.findall(r'(\w+)\s*:\s*"((?:[^"\\]|\\.)*)"', block))
        if "radio_url" not in fields and "name" not in fields: continue
        out.append({
            "id": fields.get("id", ""),
            "name": fields.get("name", "").replace('\\"', '"').strip(),
            "name_en": fields.get("name_en", "").replace('\\"', '"').strip(),
            "radio_url": fields.get("radio_url", "").strip(),
            "category": fields.get("category", "").strip(),
        })
    return out

def main():
    reqb = urllib.request.Request(BASE, headers={"User-Agent": "FoxFM-catalog-merge/1.0"})
    base = json.loads(urllib.request.urlopen(reqb, timeout=60).read().decode("utf-8"))
    stations = base["stations"]
    print("base stations:", len(stations), "revision:", base.get("revision"))
    for s in stations:
        s["urls"] = [("https://" + u[len("http://"):]) if u.startswith("http://") else u for u in s["urls"]]
    seen = set()
    for s in stations:
        for u in s["urls"]:
            seen.add(u.strip())

    req = urllib.request.Request(GIST, headers={"User-Agent": "FoxFM-catalog-merge/1.0"})
    text = urllib.request.urlopen(req, timeout=60).read().decode("utf-8")

    gist = parse_gist(text)
    print("gist stations parsed:", len(gist))

    skipped = []
    candidates = []
    for g in gist:
        u = g["radio_url"]
        if not valid_link(u):
            skipped.append((g["name"] or g["id"], "invalid link: " + u))
            continue
        if u in seen:
            skipped.append((g["name"] or g["id"], "duplicate url"))
            continue
        name = g["name"]
        if len(name) > 80:
            cut = name[:80]
            sp = cut.rfind(" ")
            if sp > 60: cut = cut[:sp]
            skipped.append((name, "name shortened to <=80 chars"))
            name = cut.strip()
        if not valid_name(name):
            skipped.append((g["name"] or g["id"], "invalid name"))
            continue
        seen.add(u)
        candidates.append({"name": name, "url": u, "gcat": g["category"], "order": g["id"]})

    def rank(c):
        g = c["gcat"]
        if g in RANK: return RANK[g]
        if "رواية" in g: return RANK["روايات"]
        if g == "منوعات": return 8
        return 7

    candidates.sort(key=lambda c: (rank(c), int(c["order"]) if c["order"].isdigit() else 999))

    room = MAX_ENTRIES - len(stations)
    if len(candidates) > room:
        for c in candidates[room:]:
            skipped.append((c["name"], "over MAX_ENTRIES"))
        candidates = candidates[:room]

    new_entries = []
    for i, c in enumerate(candidates):
        new_entries.append({
            "id": "quran-g%d" % (100 + i),
            "name": c["name"],
            "category": "quran",
            "kind": "stream",
            "urls": [c["url"]],
        })

    last_quran = max(i for i, s in enumerate(stations) if s["category"] == "quran")
    merged = stations[:last_quran + 1] + new_entries + stations[last_quran + 1:]

    ids = set()
    cats = {}
    for s in merged:
        assert ID_RE.match(s["id"]) and s["id"] not in ids, s["id"]
        ids.add(s["id"])
        assert valid_name(s["name"]), s["name"]
        assert s["category"] in ("quran","nasheed","news","sport","music","general","culture","english")
        assert s["kind"] in ("stream","page")
        assert isinstance(s["urls"], list) and 1 <= len(s["urls"]) <= (3 if s["kind"] == "stream" else 1)
        for u in s["urls"]: assert valid_link(u), u
        cats[s["category"]] = cats.get(s["category"], 0) + 1
    assert len(merged) <= MAX_ENTRIES

    doc = {"revision": NEW_REVISION, "stations": merged}
    raw = json.dumps(doc, ensure_ascii=False, separators=(",", ":"))
    data = raw.encode("utf-8")
    assert len(data) <= 96 * 1024, "catalog too big: %d" % len(data)
    open("catalog.new.json", "wb").write(data)

    print("ADDED=%d" % len(new_entries))
    print("TOTAL=%d" % len(merged))
    print("BYTES=%d" % len(data))
    print("REVISION=%d" % NEW_REVISION)
    print("CATEGORIES=" + json.dumps(cats, ensure_ascii=False, sort_keys=True))
    print("SKIPPED=%d" % len(skipped))
    for n, r in skipped:
        print("  - %s :: %s" % (n, r))
    with open("merge_summary.json", "w", encoding="utf-8") as f:
        json.dump({"added": len(new_entries), "total": len(merged), "bytes": len(data), "revision": NEW_REVISION,
                   "categories": cats, "skipped": [{"name": n, "reason": r} for n, r in skipped],
                   "new_ids": [e["id"] for e in new_entries]}, f, ensure_ascii=False, indent=1)

if __name__ == "__main__":
    main()
