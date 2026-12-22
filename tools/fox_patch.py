#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Fox FM repo maintenance patch tool. Tasks: inspect, ... """
import os, re, sys, glob, json

ROOT = os.getcwd()


def read(p):
    with open(p, 'r', encoding='utf-8', errors='replace') as f:
        return f.read()


def find_one(pattern):
    hits = sorted(glob.glob(pattern, recursive=True))
    return hits[0] if hits else None


def extract_methods(src):
    lines = src.split('\n')
    methods = []
    decl_re = re.compile(
        r'^\s*(?:@\w+\s+)*(?:(?:public|private|protected|static|final|synchronized|native|abstract)\s+)+'
        r'[\w<>\[\],\.\?\s]+?\s+(\w+)\s*\([^;{}]*\)\s*(?:throws [\w\s,\.]+)?\s*\{\s*$'
    )
    i = 0
    n = len(lines)
    while i < n:
        line = lines[i]
        st = line.strip()
        m = decl_re.match(line)
        if m and not re.match(r'(if|for|while|switch|catch|synchronized|do|try)\b', st):
            name = m.group(1)
            depth = line.count('{') - line.count('}')
            j = i
            while j + 1 < n and depth > 0:
                j += 1
                depth += lines[j].count('{') - lines[j].count('}')
            methods.append((name, i + 1, j + 1))
            i = j + 1
        else:
            i += 1
    return methods


def task_inspect(out):
    java_path = find_one('src/main/java/**/MainActivity.java')
    out.append('== FILES ==')
    out.append('MainActivity: %s size=%s' % (java_path, os.path.getsize(java_path) if java_path else 'MISSING'))
    if java_path:
        src = read(java_path)
        lines = src.split('\n')
        out.append('MainActivity lines=%d' % len(lines))
        methods = extract_methods(src)
        out.append('TOTAL_METHODS=%d' % len(methods))
        out.append('== SECTION A: method index (player-related) ==')
        for name, a, b in methods:
            if re.search(r'(play|stop|pause|prepare|release|switch|select|radio|Radio|audio|Audio|sound|Sound|token|Token|loadUrl|webview|WebView)', name):
                out.append('%s  L%d-L%d' % (name, a, b))
        out.append('== SECTION B: player method bodies ==')
        want = re.compile(r'(playFoxChannel|playAnisChannel|playRadio|playAudio|switch|stopPlay|releasePlayer|stopRadio|playChannel|playUrl|playStream)', re.I)
        for name, a, b in methods:
            if want.search(name):
                out.append('----- METHOD %s (L%d-L%d) -----' % (name, a, b))
                seg = lines[a - 1:b]
                if len(seg) > 220:
                    out.append('\n'.join(seg[:220]))
                    out.append('... [truncated %d lines]' % (len(seg) - 220))
                else:
                    out.append('\n'.join(seg))
        out.append('== SECTION C: keyword contexts ==')
        kws = ['prepareAsync', 'prepare()', 'setDataSource', 'MediaPlayer', 'postDelayed', 'Thread.sleep', 'CountDownLatch', 'onPrepared', 'await(', 'timeout', 'Timeout', 'satair_web', 'loadUrl', 'shouldInterceptRequest', 'android_asset', 'WebViewAssetLoader']
        for kw in kws:
            hits = [i for i, l in enumerate(lines) if kw in l]
            out.append('KW %s: %d hits -> lines %s' % (kw, len(hits), hits[:40]))
        out.append('== SECTION D: satair_web / html / assets strings in MainActivity ==')
        for i, l in enumerate(lines):
            if re.search(r'(satair_web|\.html|android_asset|appassets)', l):
                out.append('L%d: %s' % (i + 1, l.strip()[:300]))
        out.append('== SECTION D2: strings of the extra satair html helpers across java ==')
        names = ['404.html', 'IMPORT.html', 'auto-import', 'LVS.html', 'SPORTS.html', 'fetch-channels', 'cordova', 'stadium-bg', 'logo.png']
        java_files = sorted(glob.glob('src/main/java/**/*.java', recursive=True))
        for nm in names:
            hits = []
            for jf in java_files:
                t = read(jf)
                if nm in t:
                    hits.append(os.path.basename(jf))
            out.append('%s -> java refs: %s' % (nm, hits if hits else 'NONE'))
    out.append('== SECTION E: references in satair_web web files ==')
    web_files = []
    for base in ['src/main/assets/satair_web']:
        for dp, dn, fn in os.walk(base):
            for f in fn:
                if f.endswith(('.html', '.css', '.json')):
                    web_files.append(os.path.join(dp, f))
    for nm in ['404.html', 'IMPORT.html', 'auto-import', 'LVS.html', 'SPORTS.html', 'fetch-channels', 'cordova', 'stadium-bg', 'logo.png']:
        hits = []
        for wf in web_files:
            if os.path.basename(wf) == nm:
                continue
            t = read(wf)
            if nm in t:
                hits.append(os.path.relpath(wf, ROOT))
        out.append('%s -> web refs: %s' % (nm, hits[:6] if hits else 'NONE'))
    out.append('== SECTION F: satair_web tree (non logo_cache) ==')
    for dp, dn, fn in os.walk('src/main/assets/satair_web'):
        for f in sorted(fn):
            p = os.path.join(dp, f)
            out.append('%8d  %s' % (os.path.getsize(p), os.path.relpath(p, ROOT)))
    out.append('== SECTION G: JS colour class usage ==')
    for jp in sorted(glob.glob('src/main/assets/satair_web/static/js/main*.js', recursive=True)) + sorted(glob.glob('src/main/assets/satair_web/satair_web/static/js/main*.js', recursive=True)):
        t = read(jp)
        out.append('JS %s size=%d' % (jp, len(t)))
        for pal in ['purple', 'violet', 'fuchsia', 'indigo', 'red-', 'rose', 'amber', 'yellow', 'orange', 'blue-', 'cyan', 'green-', 'emerald']:
            cnt = len(re.findall(pal, t))
            out.append('  %s: %d' % (pal, cnt))
        for pat in ['bg-purple', 'bg-red', 'bg-amber', 'bg-yellow', 'text-purple', 'text-red', 'text-amber', 'text-yellow', 'border-purple', 'border-red', 'border-amber', 'border-yellow']:
            ms = [m.start() for m in re.finditer(pat, t)]
            if ms:
                samples = [t[max(0, m - 40):m + 60].replace('\n', ' ') for m in ms[:3]]
                out.append('  PATTERN %s count=%d samples=%s' % (pat, len(ms), json.dumps(samples, ensure_ascii=False)))
        # inline hex colour literals
        hexes = sorted(set(re.findall(r'#[0-9a-fA-F]{6}', t)))
        out.append('  HEX_LITERALS=%s' % hexes[:60])
    out.append('== SECTION H: build files ==')
    for bf in ['build.gradle', 'settings.gradle', 'gradle.properties']:
        if os.path.exists(bf):
            out.append('--- %s ---' % bf)
            out.append(read(bf))
    out.append('== SECTION I: root files ==')
    for f in sorted(os.listdir('.')):
        p = f
        if os.path.isfile(p):
            out.append('%s %d' % (f, os.path.getsize(p)))
        else:
            out.append('%s/ (dir)' % f)


def main():
    task = sys.argv[1] if len(sys.argv) > 1 else 'inspect'
    out = []
    if task == 'inspect':
        task_inspect(out)
    else:
        out.append('unknown task: %s' % task)
    report = '\n'.join(out)
    os.makedirs('tmp', exist_ok=True)
    with open('tmp/fox-inspect.txt', 'w', encoding='utf-8') as f:
        f.write(report)
    print(report[:40000])


if __name__ == '__main__':
    main()
