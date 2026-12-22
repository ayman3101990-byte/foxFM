package cc.vulpfm.app;

import android.app.AlertDialog;
import android.app.Dialog;
import android.content.ComponentName;
import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import org.json.JSONObject;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowAlertDialog;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowLooper;

import static org.junit.Assert.*;

/**
 * Multi-SDK smoke test: runs the same checks on API 23, 28, 33 and 36
 * (minSdk 23 .. targetSdk 36) with Robolectric.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = {23, 28, 33, 36}, qualifiers = "en-rSA-w320dp-h640dp-mdpi")
public final class MultiSdkSmokeTest {

    @Before public void resetState() {
        Context context = RuntimeEnvironment.getApplication();
        context.getSharedPreferences("fox", Context.MODE_PRIVATE).edit().clear().apply();
        FoxSession.resetForTests();
        AnisSession.resetForTests();
        FoxSession.get(context).access.clear();
        FoxSession.get(context).saveToken();
        AnisSession.get(context).access.clear();
        AnisSession.get(context).saveToken();
        MainActivity.tokenVerifier = null;
        MainActivity.anisTokenVerifier = null;
        disablePlaybackBinding();
    }

    @Test public void mainActivityLaunchesAndOpensTokenDialog() {
        try (ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class)) {
            MainActivity a = controller.setup().get();
            assertFalse(a.isFinishing());
            View root = a.findViewById(android.R.id.content);
            assertNotNull(root);
            assertNotNull("home favorites header missing", find(root, "الصوتيات المفضلة"));
            assertNotNull("first audio missing", find(root, "FoX FM Live 1"));
            click(root, "FoX FM Live 1");
            Dialog dialog = ShadowDialog.getLatestDialog();
            assertNotNull("token dialog did not open", dialog);
            assertTrue(dialog.isShowing());
            View dv = dialog.getWindow().getDecorView();
            assertNotNull(find(dv, "ادخل توكنك"));
            assertNotNull(find(dv, "جلب التوكن"));
            dialog.dismiss();
            ShadowLooper.idleMainLooper();
        }
    }

    @Test public void updateCheckerParsesLatestJson() throws Exception {
        String body = "{\"versionCode\":176,\"versionName\":\"v1.6.17\","
                + "\"apk\":\"https://example.invalid/FoxFM-1.6.17.apk\","
                + "\"sha256\":\"ABCDEF0123456789ABCDEF0123456789ABCDEF0123456789ABCDEF0123456789\","
                + "\"size\":7350000,\"notes\":\"fix\"}";
        UpdateChecker.Info info = UpdateChecker.parseLatestJson(body);
        assertEquals(176, info.versionCode);
        assertEquals("1.6.17", info.versionName);
        assertEquals("https://example.invalid/FoxFM-1.6.17.apk", info.apkUrl);
        assertEquals("abcdef0123456789abcdef0123456789abcdef0123456789abcdef0123456789", info.sha256);
        assertEquals(7350000L, info.size);
        assertEquals("fix", info.notes);
        UpdateChecker.Info fallback = UpdateChecker.parseLatestJson("{\"versionName\":\"1.30\",\"apkUrl\":\"http://x/y.apk\"}");
        assertEquals(40, fallback.versionCode);
        assertEquals("http://x/y.apk", fallback.apkUrl);
    }

    @Test public void versionNormalizationAndMatchScore() throws Exception {
        assertEquals("1.6.16", UpdateChecker.cleanVersion(" v1.6.16 "));
        assertEquals("1.30", UpdateChecker.cleanVersion("1.30"));
        assertEquals("", UpdateChecker.cleanVersion(null));
        assertEquals(76, UpdateChecker.versionCodeFromName("1.6.16"));
        assertEquals(40, UpdateChecker.versionCodeFromName("1.30"));
        assertEquals(203, UpdateChecker.versionCodeFromName("2.3"));
        assertEquals(0, UpdateChecker.versionCodeFromName("none"));

        JSONObject m = new JSONObject().put("date", "2026-12-18").put("time", "20:00")
                .put("status", "finished").put("homeScore", 3).put("awayScore", 1);
        assertTrue(MatchScore.hasScore(m));
        assertEquals("1 - 3", MatchScore.scoreText(m, false));
        assertEquals("3 - 1", MatchScore.scoreText(m, true));
        assertEquals(2, MatchScore.state(m, MatchScore.startMs(m) + 30 * 60 * 1000L));

        assertTrue(FoxAccess.wellFormed(" token +&1 "));
        assertFalse(FoxAccess.wellFormed("  "));
        assertFalse(FoxAccess.wellFormed("a\r\nb"));
    }

    private static void disablePlaybackBinding() {
        android.app.Application app = RuntimeEnvironment.getApplication();
        Shadows.shadowOf(app).declareComponentUnbindable(new ComponentName(app, PlayerService.class));
    }

    private static TextView find(View view, String label) {
        if (view.getVisibility() != View.VISIBLE) return null;
        if (view instanceof TextView && label.contentEquals(((TextView) view).getText())) return (TextView) view;
        if (view instanceof ViewGroup) {
            for (int i = 0; i < ((ViewGroup) view).getChildCount(); i++) {
                TextView t = find(((ViewGroup) view).getChildAt(i), label);
                if (t != null) return t;
            }
        }
        return null;
    }

    private static void click(View root, String label) {
        View v = clickable(root, label);
        assertNotNull("Missing clickable view: " + label, v);
        assertTrue("Could not click: " + label, v.performClick());
        ShadowLooper.idleMainLooper();
    }

    private static View clickable(View v, String label) {
        if (v.getVisibility() != View.VISIBLE) return null;
        if (v instanceof TextView && label.contentEquals(((TextView) v).getText())) {
            View target = v;
            while (!target.isClickable() && target.getParent() instanceof View) target = (View) target.getParent();
            if (target.isClickable()) return target;
        }
        if (v instanceof ViewGroup) {
            for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
                View found = clickable(((ViewGroup) v).getChildAt(i), label);
                if (found != null) return found;
            }
        }
        return null;
    }
}
