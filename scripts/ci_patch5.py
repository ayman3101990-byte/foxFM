import pathlib, sys
ROOT = pathlib.Path('.')

def rep(p, old, new, count=1):
    f = ROOT / p
    t = f.read_text(encoding='utf-8')
    if old not in t:
        print('MISSING', p, repr(old[:100])); sys.exit(1)
    f.write_text(t.replace(old, new, count), encoding='utf-8')

SC = 'src/main/java/cc/vulpfm/app/ScheduleClient.java'
rep(SC,
    '    private static boolean fetching;\n    private static long lastAttempt;',
    '    private static boolean fetching;\n    /** Test hook: Robolectric tests seed a cached schedule and must not hit the network. */\n    static boolean testOffline;\n    private static long lastAttempt;')
rep(SC,
    '    static void refresh(Context context, Runnable done) {\n        Context app = context.getApplicationContext();',
    '    static void refresh(Context context, Runnable done) {\n        if (testOffline) return;\n        Context app = context.getApplicationContext();')
rep(SC,
    '    static void forceRefresh(Context context, Runnable done) {\n        Context app = context.getApplicationContext();',
    '    static void forceRefresh(Context context, Runnable done) {\n        if (testOffline) return;\n        Context app = context.getApplicationContext();')
rep(SC,
    '    private static String load() throws Exception {\n        // 1.47:',
    '    private static String load() throws Exception {\n        if (testOffline) return null;\n        // 1.47:')
rep(SC,
    '            try { data = load(); } catch (Throwable ignored) { data = null; }\n            if (data != null && isValidSchedule(data)) {',
    '            try { data = load(); } catch (Throwable ignored) { data = null; }\n            if (testOffline) data = null;\n            if (data != null && isValidSchedule(data)) {')

ST = 'src/test/java/cc/vulpfm/app/ScheduleTest.java'
rep(ST,
    'import org.junit.Test;\n',
    'import org.junit.After;\nimport org.junit.Before;\nimport org.junit.Test;\n')
rep(ST,
    '    private static String cacheKey() {\n        return ScheduleClient.date(0) + "/" + TimeZone.getDefault().getID() + "/" + ScheduleClient.CACHE_SCHEMA;\n    }\n',
    '    private static String cacheKey() {\n        return ScheduleClient.date(0) + "/" + TimeZone.getDefault().getID() + "/" + ScheduleClient.CACHE_SCHEMA;\n    }\n\n    @Before public void goOffline() { ScheduleClient.testOffline = true; }\n    @After public void backOnline() { ScheduleClient.testOffline = false; }\n')

print('round 5 patch applied')
