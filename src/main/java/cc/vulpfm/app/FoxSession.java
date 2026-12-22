package cc.vulpfm.app;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.Arrays;

/** Main-thread state shared by the Activity and playback service. The token is stored only
 *  in the app's private preferences (cloud backup is disabled in the manifest). */
final class FoxSession {
    private static FoxSession instance;
    final FoxAccess.Session access;
    private final Context appContext;
    private final SharedPreferences prefs;

    private FoxSession(Context context) {
        appContext = context;
        prefs = appContext.getSharedPreferences("fox", Context.MODE_PRIVATE);
        access = new FoxAccess.Session(prefs.getString("token", null));
    }

    static FoxSession get(Context context) {
        Context app = context.getApplicationContext();
        if (instance == null || instance.appContext != app) instance = new FoxSession(app);
        return instance;
    }

    static void resetForTests() { instance = null; }

    void saveToken() {
        FoxAccess.TokenGrant grant = access.grant();
        char[] token = grant == null ? null : grant.tokenCopy();
        prefs.edit().putString("token", token == null ? null : new String(token)).apply();
        if (token != null) Arrays.fill(token, '\0');
    }
}
