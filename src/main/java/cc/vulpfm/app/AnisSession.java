package cc.vulpfm.app;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.Arrays;

/** Main-thread state for the separate Anis FM token (prefs key anis_token). */
final class AnisSession {
    private static AnisSession instance;
    final AnisAccess.Session access;
    private final Context appContext;
    private final SharedPreferences prefs;

    private AnisSession(Context context) {
        appContext = context;
        prefs = appContext.getSharedPreferences("fox", Context.MODE_PRIVATE);
        access = new AnisAccess.Session(prefs.getString("anis_token", null));
    }

    static AnisSession get(Context context) {
        Context app = context.getApplicationContext();
        if (instance == null || instance.appContext != app) instance = new AnisSession(app);
        return instance;
    }

    static void resetForTests() { instance = null; }

    void saveToken() {
        AnisAccess.TokenGrant grant = access.grant();
        char[] token = grant == null ? null : grant.tokenCopy();
        prefs.edit().putString("anis_token", token == null ? null : new String(token)).apply();
        if (token != null) Arrays.fill(token, '\0');
    }
}
