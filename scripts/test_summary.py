import glob
import xml.etree.ElementTree as ET

tests = failures = errors = skipped = 0
lines = []
for f in sorted(glob.glob('build/test-results/testDebugUnitTest/*.xml')):
    r = ET.parse(f).getroot()
    tests += int(r.get('tests', 0) or 0)
    failures += int(r.get('failures', 0) or 0)
    errors += int(r.get('errors', 0) or 0)
    skipped += int(r.get('skipped', 0) or 0)
    for tc in r.iter('testcase'):
        for kind in ('failure', 'error'):
            el = tc.find(kind)
            if el is not None:
                msg = (el.get('message') or el.text or '').strip().splitlines()
                first = msg[0][:240] if msg else ''
                lines.append(f"FAIL {tc.get('classname')}.{tc.get('name')} [{kind}]: {first}")

for line in lines:
    print(line)
print(f"TOTAL tests={tests} failures={failures} errors={errors} skipped={skipped}")
