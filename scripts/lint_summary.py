import os
import xml.etree.ElementTree as ET

path = 'build/reports/lint-results-debug.xml'
if not os.path.exists(path):
    print('lint-results-debug.xml not found')
    raise SystemExit(0)

root = ET.parse(path).getroot()
errs, warns = [], []
for issue in root.iter('issue'):
    sev = issue.get('severity') or ''
    loc = issue.find('location')
    where = ''
    if loc is not None:
        where = (loc.get('file') or '') + ':' + (loc.get('line') or '')
    text = f"{issue.get('id')} [{sev}] {(issue.get('message') or '')[:200]} @ {where}"
    if sev in ('Fatal', 'Error'):
        errs.append(text)
    else:
        warns.append(text)

print(f"LINT errors={len(errs)} warnings={len(warns)}")
for e in errs:
    print('ERROR ' + e)
for w in warns[:80]:
    print('WARN ' + w)
if len(warns) > 80:
    print(f'... and {len(warns) - 80} more warnings')

summary = os.environ.get('GITHUB_STEP_SUMMARY')
if summary:
    with open(summary, 'a', encoding='utf-8') as fh:
        fh.write(f"## Android Lint (debug)\n- Errors: {len(errs)}\n- Warnings: {len(warns)}\n")
        for e in errs:
            fh.write(f"- ERROR: {e}\n")

raise SystemExit(1 if errs else 0)
