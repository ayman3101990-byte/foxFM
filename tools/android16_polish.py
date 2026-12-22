import os
import subprocess

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

def p(rel):
    return os.path.join(ROOT, rel)

def read(rel):
    with open(p(rel), encoding='utf-8') as f:
        return f.read()

def write(rel, s):
    with open(p(rel), 'w', encoding='utf-8') as f:
        f.write(s)

def rep(rel, old, new, count=1):
    s = read(rel)
    c = s.count(old)
    if c != count:
        raise SystemExit('MATCH COUNT %d (expected %d) in %s for: %r' % (c, count, rel, old[:160]))
    write(rel, s.replace(old, new))
    print('patched', rel)

def git(*args):
    subprocess.run(['git'] + list(args), cwd=ROOT, check=True)

MAIN = 'src/main/java/cc/vulpfm/app/MainActivity.java'
rep(MAIN,
    '''    private void applySystemBars() {
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        if (Build.VERSION.SDK_INT >= 23) {''',
    '''    private void applySystemBars() {
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        // Android 11+ (incl. Android 15/16 edge-to-edge): light/dark system bar icons via
        // WindowInsetsController; the old systemUiVisibility flags are deprecated there.
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                android.view.WindowInsetsController c = getWindow().getInsetsController();
                if (c != null) {
                    int mask = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                            | android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                    c.setSystemBarsAppearance(isDark ? 0 : mask, mask);
                }
            } catch (Throwable ignored) { }
        }
        if (Build.VERSION.SDK_INT >= 23) {''')

PL = 'src/main/java/cc/vulpfm/app/PlayerService.java'
rep(PL,
    '    @Override public IBinder onBind(Intent i) { return binder; }\n',
    '    @Override public IBinder onBind(Intent i) { return binder; }\n\n    /** Android 15/16: modern stopForeground without the deprecated boolean flag. */\n    private void stopForegroundCompat() {\n        try {\n            if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE);\n            else stopForeground(true);\n        } catch (Throwable ignored) { }\n    }\n')
s = read(PL)
if s.count('stopForeground(true)') >= 1 and 'stopForegroundCompat' in s:
    s = s.replace('stopForeground(true);', 'stopForegroundCompat();')
    # keep the helper's own fallback call intact
    s = s.replace('else stopForegroundCompat();', 'else stopForeground(true);')
    write(PL, s)
    print('patched stopForeground ->', s.count('stopForegroundCompat();'), 'calls')

git('config', 'user.email', 'bot@example.com')
git('config', 'user.name', 'fox-bot')
git('add', MAIN, PL)
git('commit', '-m', 'Android 16 polish: light/dark system bars via WindowInsetsController (API 30+), stopForegroundCompat (API 24+)')
git('push', 'origin', 'HEAD:main')
print('PUSHED')
