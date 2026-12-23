#!/usr/bin/env python3
"""1.6.18 patch2: the running favourite card (box + frame + logo) scales to 110% in
both Fox FM and Anis FM; neighbours no longer clip the enlarged card."""
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
p = ROOT / "src/main/java/cc/vulpfm/app/MainActivity.java"
s = p.read_text(encoding="utf-8")

old = "            try { sc.logo.setScaleX(on ? 1.10f : 1f); sc.logo.setScaleY(on ? 1.10f : 1f); } catch (Throwable ignored) { }\n"
new = (
    "            try {\n"
    "                sc.logo.setScaleX(1f);\n"
    "                sc.logo.setScaleY(1f);\n"
    "                sc.box.setTranslationZ(on ? 2f : 0f);\n"
    "                sc.box.setScaleX(on ? 1.10f : 1f);\n"
    "                sc.box.setScaleY(on ? 1.10f : 1f);\n"
    "            } catch (Throwable ignored) { }\n"
)
n = s.count(old)
if n != 2:
    raise SystemExit(f"logo scale block count {n}")
s = s.replace(old, new)

pairs = [
    (
        "        stationScroll.addView(stationRow, new HorizontalScrollView.LayoutParams(-2, -2));\n",
        "        stationScroll.addView(stationRow, new HorizontalScrollView.LayoutParams(-2, -2));\n"
        "        stationScroll.setClipChildren(false);\n"
        "        stationScroll.setClipToPadding(false);\n"
        "        stationRow.setClipChildren(false);\n"
        "        stationRow.setClipToPadding(false);\n",
    ),
    (
        "        anisStationScroll.addView(anisStationRow, new HorizontalScrollView.LayoutParams(-2, -2));\n",
        "        anisStationScroll.addView(anisStationRow, new HorizontalScrollView.LayoutParams(-2, -2));\n"
        "        anisStationScroll.setClipChildren(false);\n"
        "        anisStationScroll.setClipToPadding(false);\n"
        "        anisStationRow.setClipChildren(false);\n"
        "        anisStationRow.setClipToPadding(false);\n",
    ),
]
for a, b in pairs:
    c = s.count(a)
    if c != 1:
        raise SystemExit(f"anchor count {c}: {a[:60]!r}")
    s = s.replace(a, b)
p.write_text(s, encoding="utf-8")
print("patched MainActivity: active favourite card scales 110% (Fox + Anis)")
print("OK")
