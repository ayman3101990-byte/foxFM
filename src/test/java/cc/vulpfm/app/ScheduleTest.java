package cc.vulpfm.app;

import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowAlertDialog;
import org.robolectric.shadows.ShadowLooper;

import java.util.TimeZone;

import static org.junit.Assert.*;

/** Schedule tab from live-feed.net (Arabic names, channels, device time). */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34, qualifiers="ar-rEG-w390dp-h740dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ScheduleTest {

    private static String cacheKey() {
        return ScheduleClient.date(0) + "/" + TimeZone.getDefault().getID() + "/" + ScheduleClient.CACHE_SCHEMA;
    }

    @Before public void goOffline() { ScheduleClient.testOffline = true; }
    @After public void backOnline() { ScheduleClient.testOffline = false; }

    private static void seedToday(Context context) throws Exception {
        JSONObject match = new JSONObject()
                .put("scope", "0")
                .put("date", ScheduleClient.date(0))
                .put("time", "20:30")
                .put("riyadhDate", ScheduleClient.date(0))
                .put("riyadhTime", "21:30")
                .put("timeRaw", false)
                .put("sport", "football")
                .put("country", "Spain")
                .put("league", "كأس ملك إسبانيا")
                .put("leagueEn", "Copa Del Rey")
                .put("home", "قادس")
                .put("homeEn", "Cádiz")
                .put("away", "سبورتينغ")
                .put("awayEn", "Sporting")
                .put("satellites", new JSONArray())
                .put("channels", new JSONArray()
                        .put(new JSONObject().put("name", "MBC Shahid").put("commentator", "عبدالله المحيسن")
                                .put("online", true).put("coverage", new JSONArray())));
        JSONObject root = new JSONObject().put("matches", new JSONArray().put(match))
                .put("fetchedZone", TimeZone.getDefault().getID());
        context.getSharedPreferences("fox_schedule", Context.MODE_PRIVATE).edit()
                .putString("key", cacheKey()).putString("data", root.toString())
                .putLong("fetchedMs", System.currentTimeMillis()).apply();
    }

    @Test public void scheduleTabShowsArabicTeamsTimeAndSatAirControls() throws Exception {
        Context context = RuntimeEnvironment.getApplication();
        context.getSharedPreferences("fox", Context.MODE_PRIVATE).edit().clear().putString("token", "t").apply();
        seedToday(context);
        FoxSession.resetForTests();
        disablePlaybackBinding();
        try (ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class)) {
            MainActivity a = controller.setup().get();
            View root = a.findViewById(android.R.id.content);
            click(root, "الجدول");
            openNativeSchedule(root);
            assertNotNull(find(root, "جدول المباريات"));
            assertContains(root, "بتوقيت الرياض");
            // Sat Air-style controls: اليوم + مباشر + week days + team search
            assertContains(root, "اليوم");
            assertContains(root, "مباشر");
            assertTrue(hasEditHint(root, "ابحث عن فريق..."));
            assertContains(root, "قادس");
            assertContains(root, "سبورتينغ");
            assertContains(root, "8:30 م");
            // tapping the match row opens the Sat Air-style details dialog
            click(root, "قادس");
            AlertDialog dialog = ShadowAlertDialog.getLatestAlertDialog();
            assertNotNull(dialog);
            View decor = dialog.getWindow().getDecorView();
            assertContainsAnywhere(decor, "تفاصيل المباراة");
            assertContainsAnywhere(decor, "القنوات الناقلة");
            assertContainsAnywhere(decor, "MBC Shahid");
            assertContainsAnywhere(decor, "عبدالله المحيسن");
            // 1.5.01: «تفاصيل المباراة» now carries the match facts, not the channel list
            assertContainsAnywhere(decor, "البطولة:");
            assertContainsAnywhere(decor, "التاريخ:");
            assertContainsAnywhere(decor, "القناة الرئيسية:");
            assertContainsAnywhere(decor, "كأس ملك إسبانيا");
            dialog.dismiss();
        }
    }

    private static void seedTwoChannels(Context context) throws Exception {
        JSONObject match = new JSONObject()
                .put("scope", "0")
                .put("date", ScheduleClient.date(0))
                .put("time", "20:30")
                .put("riyadhTime", "21:30")
                .put("timeRaw", false)
                .put("sport", "football")
                .put("country", "Spain")
                .put("league", "كأس ملك إسبانيا")
                .put("leagueEn", "Copa Del Rey")
                .put("home", "قادس")
                .put("homeEn", "Cádiz")
                .put("away", "سبورتينغ")
                .put("awayEn", "Sporting")
                .put("satellites", new JSONArray())
                .put("channels", new JSONArray()
                        .put(new JSONObject().put("name", "MBC Shahid").put("commentator", "عبدالله المحيسن")
                                .put("online", true).put("coverage", ""))
                        .put(new JSONObject().put("name", "beIN Sports 2").put("commentator", "فهد العتيبي")
                                .put("online", false).put("coverage", "")));
        JSONObject root = new JSONObject().put("matches", new JSONArray().put(match))
                .put("fetchedZone", TimeZone.getDefault().getID());
        context.getSharedPreferences("fox_schedule", Context.MODE_PRIVATE).edit()
                .putString("key", cacheKey()).putString("data", root.toString())
                .putLong("fetchedMs", System.currentTimeMillis()).apply();
    }

    @Test public void matchDetailsListChannelsWithFallbackNames() throws Exception {
        Context context = RuntimeEnvironment.getApplication();
        context.getSharedPreferences("fox", Context.MODE_PRIVATE).edit().clear().putString("token", "t").apply();
        seedTwoChannels(context);
        FoxSession.resetForTests();
        disablePlaybackBinding();
        try (ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class)) {
            MainActivity a = controller.setup().get();
            View root = a.findViewById(android.R.id.content);
            click(root, "الجدول");
            openNativeSchedule(root);
            assertContains(root, "قادس");
            click(root, "قادس");
            AlertDialog dialog = ShadowAlertDialog.getLatestAlertDialog();
            assertNotNull(dialog);
            View decor = dialog.getWindow().getDecorView();
            assertContainsAnywhere(decor, "MBC Shahid");
            assertContainsAnywhere(decor, "beIN Sports 2");
            assertContainsAnywhere(decor, "عبدالله المحيسن");
            assertContainsAnywhere(decor, "فهد العتيبي");
            assertContainsAnywhere(decor, "يعرض أيضاً على");
            dialog.dismiss();
        }
    }

    @Test public void finishedMatchShowsFinalScoreAndEnded() throws Exception {
        Context context = RuntimeEnvironment.getApplication();
        context.getSharedPreferences("fox", Context.MODE_PRIVATE).edit().clear().putString("token", "t").apply();
        JSONObject match = new JSONObject()
                .put("scope", "0")
                .put("date", ScheduleClient.date(0))
                .put("time", "20:00")
                .put("riyadhTime", "20:00")
                .put("timeRaw", false)
                .put("sport", "football")
                .put("country", "France")
                .put("league", "كأس فرنسا")
                .put("leagueEn", "Coupe De France")
                .put("home", "نيس")
                .put("homeEn", "Nice")
                .put("away", "تولوز")
                .put("awayEn", "Toulouse")
                .put("status", "finished")
                .put("homeScore", 3)
                .put("awayScore", 1)
                .put("satellites", "")
                .put("channels", new JSONArray());
        JSONObject root = new JSONObject().put("matches", new JSONArray().put(match))
                .put("fetchedZone", TimeZone.getDefault().getID());
        context.getSharedPreferences("fox_schedule", Context.MODE_PRIVATE).edit()
                .putString("key", cacheKey()).putString("data", root.toString())
                .putLong("fetchedMs", System.currentTimeMillis()).apply();
        FoxSession.resetForTests();
        disablePlaybackBinding();
        try (ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class)) {
            MainActivity a = controller.setup().get();
            View rootView = a.findViewById(android.R.id.content);
            click(rootView, "الجدول");
            openNativeSchedule(rootView);
            // Arabic RTL row: away digit on the left, home digit on the right
            assertContains(rootView, "1 - 3");
            assertContains(rootView, "انتهت");
            click(rootView, "نيس");
            AlertDialog dialog = ShadowAlertDialog.getLatestAlertDialog();
            assertNotNull(dialog);
            View decor = dialog.getWindow().getDecorView();
            assertContainsAnywhere(decor, "1 - 3");
            assertContainsAnywhere(decor, "انتهت");
            dialog.dismiss();
        }
    }

    @Test public void cachedScheduleIsReturnedOnlyWhenStored() {
        Context context = RuntimeEnvironment.getApplication();
        SharedPreferences p = context.getSharedPreferences("fox_schedule", Context.MODE_PRIVATE);
        p.edit().clear().apply();
        assertNull(ScheduleClient.cached(context));
        p.edit().putString("data", "{\"matches\":[]}").apply();
        assertEquals("{\"matches\":[]}", ScheduleClient.cached(context));
        p.edit().clear().apply();
        assertNull(ScheduleClient.cached(context));
    }

    @Test public void scheduleLogosResolveOnlyFromLiveFeed() {
        assertEquals("https://live-feed.net/static/schedule-icons/football/x/Team.png",
                ScheduleClient.resolveAsset("/static/schedule-icons/football/x/Team.png"));
        assertEquals("", ScheduleClient.resolveAsset("https://evil.example/logo.png"));
        assertEquals("", ScheduleClient.resolveAsset(""));
    }

    @Test public void clearCacheRemovesLogoAndUpdateFolders() throws Exception {
        Context context = RuntimeEnvironment.getApplication();
        java.io.File logo = new java.io.File(new java.io.File(context.getCacheDir(), "logos"), "a.img");
        logo.getParentFile().mkdirs();
        try (java.io.FileOutputStream out = new java.io.FileOutputStream(logo)) { out.write(new byte[]{1, 2, 3}); }
        java.io.File upd = new java.io.File(new java.io.File(context.getCacheDir(), "updates"), "old.apk");
        upd.getParentFile().mkdirs();
        try (java.io.FileOutputStream out = new java.io.FileOutputStream(upd)) { out.write(new byte[]{4, 5}); }
        assertTrue(logo.exists() && upd.exists());
        long freed = CacheCleaner.clearAll(context);
        assertTrue(freed >= 5);
        assertFalse(logo.exists());
        assertFalse(upd.exists());
    }

    private static void openNativeSchedule(View root) {
        if (containsText(root, "بتوقيت الرياض")) return;
        TextView title = find(root, "جدول المباريات");
        assertNotNull("schedule title missing", title);
        View v = title;
        while (!v.isLongClickable() && v.getParent() instanceof View) v = (View) v.getParent();
        assertTrue("schedule header has no native toggle", v.isLongClickable() && v.performLongClick());
        ShadowLooper.idleMainLooper();
        click(root, "المباريات");
    }

    private static void disablePlaybackBinding() {
        android.app.Application app = RuntimeEnvironment.getApplication();
        Shadows.shadowOf(app).declareComponentUnbindable(new ComponentName(app, PlayerService.class));
    }

    private static boolean hasEditHint(View view, String hint) {
        if (view instanceof android.widget.EditText
                && hint.contentEquals(((android.widget.EditText) view).getHint() == null ? "" : ((android.widget.EditText) view).getHint())) return true;
        if (view instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) view).getChildCount(); i++) {
            if (hasEditHint(((ViewGroup) view).getChildAt(i), hint)) return true;
        }
        return false;
    }

    private static TextView find(View view, String label) {
        if (view.getVisibility() != View.VISIBLE) return null;
        if (view instanceof TextView && label.contentEquals(((TextView) view).getText())) return (TextView) view;
        if (view instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) view).getChildCount(); i++) {
            TextView t = find(((ViewGroup) view).getChildAt(i), label);
            if (t != null) return t;
        }
        return null;
    }

    private static boolean containsTextAnywhere(View view, String fragment) {
        if (view instanceof TextView && ((TextView) view).getText().toString().contains(fragment)) return true;
        if (view instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) view).getChildCount(); i++) {
            if (containsTextAnywhere(((ViewGroup) view).getChildAt(i), fragment)) return true;
        }
        return false;
    }

    private static void assertContainsAnywhere(View root, String fragment) {
        assertTrue("Missing text: " + fragment, containsTextAnywhere(root, fragment));
    }

    private static boolean containsText(View view, String fragment) {
        if (view.getVisibility() != View.VISIBLE) return false;
        if (view instanceof TextView && ((TextView) view).getText().toString().contains(fragment)) return true;
        if (view instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) view).getChildCount(); i++) {
            if (containsText(((ViewGroup) view).getChildAt(i), fragment)) return true;
        }
        return false;
    }

    private static void assertContains(View root, String fragment) {
        assertTrue("Missing text: " + fragment, containsText(root, fragment));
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
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
            View found = clickable(((ViewGroup) v).getChildAt(i), label);
            if (found != null) return found;
        }
        return null;
    }
}
