package cc.vulpfm.app;

import android.app.AlertDialog;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.net.Uri;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;
import org.junit.After;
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

import java.io.File;
import java.io.FileOutputStream;
import java.nio.file.Files;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34, qualifiers="en-rSA-w320dp-h640dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class TokenUiTest {
    @After public void clearVerifier() {
        MainActivity.tokenVerifier = null;
        MainActivity.anisTokenVerifier = null;
    }

    @Test public void lockedActivateCopyExportChangeAndRemove() throws Exception {
        Context context = RuntimeEnvironment.getApplication();
        context.getSharedPreferences("fox", Context.MODE_PRIVATE).edit().clear().apply();
        FoxSession.resetForTests();
        AnisSession.resetForTests();
        FoxSession.get(context).access.clear();
        FoxSession.get(context).saveToken();
        AnisSession.get(context).access.clear();
        AnisSession.get(context).saveToken();
        MainActivity.tokenVerifier = (token, channel) ->
                "token +&1".equals(token) || "token-2".equals(token)
                        ? FoxTokenPath.State.AUDIO_RESPONSE : FoxTokenPath.State.DENIED;
        disablePlaybackBinding();
        try (ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class)) {
            MainActivity a = controller.setup().get();
            View root = a.findViewById(android.R.id.content);
            assertNotNull(find(root, "تفعيل التوكن"));
            capture(root, "foxfm-15-home", 320, 640);
            click(root, "ملفات");
            assertNotNull(find(root, "صوتيات FoX FM فقط"));
            click(root, "صوتيات FoX FM فقط");
            click(root, "M3U");
            AlertDialog lockedDialog = ShadowAlertDialog.getLatestAlertDialog();
            assertNotNull("locked files must ask for the token", lockedDialog);
            assertNotNull(find(lockedDialog.getWindow().getDecorView(), "ادخل توكنك"));
            lockedDialog.dismiss();
            ShadowLooper.idleMainLooper();
            click(root, "إذاعات");
            assertNotNull(find(root, "القرآن"));
            click(root, "الرئيسية");
            click(root, "FoX FM Live 1");
            AlertDialog dialog = ShadowAlertDialog.getLatestAlertDialog();
            assertNotEquals(0, dialog.getWindow().getAttributes().flags & android.view.WindowManager.LayoutParams.FLAG_SECURE);
            View dialogView = dialog.getWindow().getDecorView();
            assertNotNull(find(dialogView, "ادخل توكنك"));
            assertNotNull(find(dialogView, "جلب التوكن"));
            EditText edit = edit(dialogView);
            assertNotNull(edit);
            save(dialog, edit, "  ");
            assertTrue(dialog.isShowing());
            assertNotNull(edit.getError());
            capture(dialogView, "foxfm-15-token-dialog", 320, 420);
            save(dialog, edit, "token +&1");
            assertFalse(dialog.isShowing());
            assertNotNull(find(root, "اختر صوتية للاستماع"));
            // 1.5.02: a stored token plays at once without showing the token window
            click(root, "FoX FM Live 1");
            assertFalse(ShadowAlertDialog.getLatestAlertDialog().isShowing());
            click(root, "ملفات");
            assertNotNull(find(root, "صوتيات FoX FM فقط"));
            assertNotNull(find(root, "M3U8"));
            assertNotNull(find(root, "M3U"));
            assertNotNull(find(root, "TXT"));
            assertNotNull(find(root, "CFG"));
            assertNotNull(find(root, "XML"));
            assertNotNull(find(root, "JSON"));
            capture(root, "foxfm-17-links", 320, 640);
            click(root, "M3U");
            Intent pick = Shadows.shadowOf(a).getNextStartedActivityForResult().intent;
            assertEquals(Intent.ACTION_CREATE_DOCUMENT, pick.getAction());
            assertEquals("FoXFM.m3u", pick.getStringExtra(Intent.EXTRA_TITLE));
            File out = File.createTempFile("foxfm-playlist", ".m3u");
            try {
                a.onActivityResult(91, MainActivity.RESULT_OK, new Intent().setData(Uri.fromFile(out)));
                assertArrayEquals(FoxAccess.export(FoxSession.get(a).access.grant(), FoxAccess.Format.M3U),
                        Files.readAllBytes(out.toPath()));
            } finally { Files.deleteIfExists(out.toPath()); }
            click(root, "الإعدادات");
            assertNotNull(find(root, "تغيير التوكن"));
            click(root, "تغيير التوكن");
            dialog = ShadowAlertDialog.getLatestAlertDialog();
            edit = edit(dialog.getWindow().getDecorView());
            save(dialog, edit, "token-2");
            assertFalse(dialog.isShowing());
            click(root, "ملفات");
            click(root, "M3U");
            Intent pick2 = Shadows.shadowOf(a).getNextStartedActivityForResult().intent;
            assertEquals("FoXFM.m3u", pick2.getStringExtra(Intent.EXTRA_TITLE));
            a.onActivityResult(91, MainActivity.RESULT_CANCELED, new Intent());
            click(root, "الإعدادات");
            click(root, "إزالة توكن FoX FM");
            AlertDialog removal = ShadowAlertDialog.getLatestAlertDialog();
            assertNotNull(find(removal.getWindow().getDecorView(), Lang.t(a, "tokenRemoveNote")));
            removal.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
            ShadowLooper.idleMainLooper();
            assertNull(a.getSharedPreferences("fox", Context.MODE_PRIVATE).getString("token", null));
            click(root, "ملفات");
            click(root, "M3U");
            AlertDialog lockedAgain = ShadowAlertDialog.getLatestAlertDialog();
            assertNotNull(lockedAgain);
            assertNotNull(find(lockedAgain.getWindow().getDecorView(), "ادخل توكنك"));
            lockedAgain.dismiss();
        }
    }

    @Test public void rejectedOrUnreachableTokenKeepsWindowOpenAndSavesNothing() throws Exception {
        Context context = RuntimeEnvironment.getApplication();
        context.getSharedPreferences("fox", Context.MODE_PRIVATE).edit().clear().apply();
        FoxSession.resetForTests();
        AnisSession.resetForTests();
        FoxSession.get(context).access.clear();
        FoxSession.get(context).saveToken();
        AnisSession.get(context).access.clear();
        AnisSession.get(context).saveToken();
        disablePlaybackBinding();
        MainActivity.tokenVerifier = (token, channel) -> FoxTokenPath.State.DENIED;
        try (ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class)) {
            MainActivity a = controller.setup().get();
            View root = a.findViewById(android.R.id.content);
            click(root, "FoX FM Live 2");
            AlertDialog dialog = ShadowAlertDialog.getLatestAlertDialog();
            View dv = dialog.getWindow().getDecorView();
            assertNotNull(find(dv, "ادخل توكنك"));
            EditText edit = edit(dv);
            save(dialog, edit, "bad-token");
            assertTrue(dialog.isShowing());
            assertNotNull(edit.getError());
            assertNull(a.getSharedPreferences("fox", Context.MODE_PRIVATE).getString("token", null));
            assertNull(FoxSession.get(a).access.grant());
            // «جلب التوكن» beside the field opens the existing Telegram/portal options
            click(dv, "جلب التوكن");
            AlertDialog get = ShadowAlertDialog.getLatestAlertDialog();
            assertNotSame(dialog, get);
            assertNotNull(find(get.getWindow().getDecorView(), "بوت تيليغرام"));
            assertNotNull(find(get.getWindow().getDecorView(), "بوابة التوكن"));
            assertNotNull(find(get.getWindow().getDecorView(), "@FoX_FM_Token_bot"));
            get.dismiss();
            ShadowLooper.idleMainLooper();
            // unreachable check: nothing is saved while the window stays open
            MainActivity.tokenVerifier = (token, channel) -> FoxTokenPath.State.UNAVAILABLE;
            save(dialog, edit, "some-token");
            assertTrue(dialog.isShowing());
            assertNotNull(edit.getError());
            assertNull(a.getSharedPreferences("fox", Context.MODE_PRIVATE).getString("token", null));
            dialog.dismiss();
        }
    }

    @Test public void tokenFormatCheckRejectsBlankControlAndLongInput() {
        assertFalse(FoxAccess.wellFormed(null));
        assertFalse(FoxAccess.wellFormed("   "));
        assertFalse(FoxAccess.wellFormed("a\r\nb"));
        assertFalse(FoxAccess.wellFormed("\uD800"));
        char[] longToken = new char[2049];
        java.util.Arrays.fill(longToken, 'a');
        assertFalse(FoxAccess.wellFormed(new String(longToken)));
        assertTrue(FoxAccess.wellFormed(" token +&1 "));
    }

    @Test @Config(sdk=34, qualifiers="en-rSA-w390dp-h740dp-mdpi")
    public void darkSettingsPreviewAndRestore() throws Exception {
        disablePlaybackBinding();
        Context context = RuntimeEnvironment.getApplication();
        context.getSharedPreferences("fox", Context.MODE_PRIVATE).edit().clear()
                .putBoolean("dark", true).putString("token", "token-dark").apply();
        FoxSession.resetForTests();
        AnisSession.resetForTests();
        try (ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class)) {
            MainActivity a = controller.setup().get();
            View root = a.findViewById(android.R.id.content);
            assertNotNull(find(root, "اختر صوتية للاستماع"));
            // 1.5.02: stored token → pressing an audio never opens the token window
            click(root, "FoX FM Live 1");
            assertNull(ShadowAlertDialog.getLatestAlertDialog());
            click(root, "الإعدادات");
            assertNotNull(find(root, "تغيير التوكن"));
            assertNotNull(find(root, "إزالة توكن FoX FM"));
            capture(root, "foxfm-17-settings-dark", 390, 740);
        }
    }

    @Test public void protectedDatasourceUsesOpaqueMediaUriAndWipesCredential() throws Exception {
        char[] input = "fixture +&never-logged".toCharArray();
        ProtectedFoxDataSource.Credential credential = new ProtectedFoxDataSource.Credential(input, 8);
        String playlist = "#EXTM3U\n#EXTINF:10,\nseg1.ts?token=LEAK\n";
        ProtectedFoxDataSource d = new ProtectedFoxDataSource(credential, request -> {
            assertEquals("https://vulpfm.cc/5?token=fixture%20%2B%26never-logged", request.toExternalForm());
            ProtectedPathTest.Fake f = new ProtectedPathTest.Fake(request, 200, "application/vnd.apple.mpegurl");
            f.body = playlist.getBytes(java.nio.charset.StandardCharsets.UTF_8);
            return f;
        }, 8);
        assertThrows(FoxTokenPath.Failure.class,
                () -> d.open(new androidx.media3.datasource.DataSpec(Uri.parse("https://vulpfm.cc/live1"))));
        assertThrows(FoxTokenPath.Failure.class,
                () -> d.open(new androidx.media3.datasource.DataSpec(ProtectedFoxDataSource.uriFor(9))));
        androidx.media3.datasource.DataSpec spec = new androidx.media3.datasource.DataSpec(ProtectedFoxDataSource.uriFor(8));
        long len = d.open(spec);
        assertTrue(len > 0);
        assertEquals(ProtectedFoxDataSource.uriFor(8), d.getUri());
        byte[] out = new byte[(int) len];
        int read = d.read(out, 0, out.length);
        assertTrue(read > 0);
        String text = new String(out, 0, read, java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(text.contains("foxfm-protected://rdo.vulpfm.cc/hls/5/seg1.ts"));
        assertFalse(text.contains("token"));
        assertFalse(text.contains("LEAK"));
        d.close();
        credential.clear();
        for (char ch : input) assertEquals(0, ch);
        assertThrows(FoxTokenPath.Failure.class, () -> d.open(spec));
    }

    @Test public void homeFavoriteAudiosPanelAndNoOldTitle() throws Exception {
        Context context = RuntimeEnvironment.getApplication();
        context.getSharedPreferences("fox", Context.MODE_PRIVATE).edit().clear()
                .putStringSet("favs", new java.util.HashSet<>(java.util.Arrays.asList("4"))).apply();
        FoxSession.resetForTests();
        AnisSession.resetForTests();
        disablePlaybackBinding();
        try (ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class)) {
            MainActivity a = controller.setup().get();
            View root = a.findViewById(android.R.id.content);
            assertNotNull(find(root, "الصوتيات المفضلة"));
            assertNull(find(root, "المحطات المتاحة"));
            assertNotNull(find(root, "FoX FM 1"));
        }
    }

    @Test public void anisTabTokenGateAndGetTokenDialog() throws Exception {
        Context context = RuntimeEnvironment.getApplication();
        context.getSharedPreferences("fox", Context.MODE_PRIVATE).edit().clear().apply();
        FoxSession.resetForTests();
        AnisSession.resetForTests();
        FoxSession.get(context).access.clear();
        FoxSession.get(context).saveToken();
        AnisSession.get(context).access.clear();
        AnisSession.get(context).saveToken();
        disablePlaybackBinding();
        MainActivity.anisTokenVerifier = (token, channel) ->
                "anis-ok".equals(token) ? AnisTokenPath.State.AUDIO_RESPONSE : AnisTokenPath.State.DENIED;
        try (ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class)) {
            MainActivity a = controller.setup().get();
            View root = a.findViewById(android.R.id.content);
            click(root, "أنيس");
            assertNotNull(find(root, "الصوتيات المفضلة"));
            assertNotNull(find(root, "Anis Max 1"));
            click(root, "Anis Max 1");
            AlertDialog dialog = ShadowAlertDialog.getLatestAlertDialog();
            View dv = dialog.getWindow().getDecorView();
            assertNotNull(find(dv, "ادخل توكنك"));
            assertNotNull(find(dv, "جلب التوكن"));
            click(dv, "جلب التوكن");
            AlertDialog get = ShadowAlertDialog.getLatestAlertDialog();
            assertNotSame(dialog, get);
            assertNotNull(find(get.getWindow().getDecorView(), "@AnisFM_Tokens_bot"));
            assertNotNull(find(get.getWindow().getDecorView(), "anisfm.pp.ua/get-token"));
            get.dismiss();
            ShadowLooper.idleMainLooper();
            EditText edit = edit(dv);
            save(dialog, edit, "bad-anis");
            assertTrue(dialog.isShowing());
            assertNotNull(edit.getError());
            assertNull(a.getSharedPreferences("fox", Context.MODE_PRIVATE).getString("anis_token", null));
            save(dialog, edit, "anis-ok");
            assertFalse(dialog.isShowing());
            assertEquals("anis-ok", a.getSharedPreferences("fox", Context.MODE_PRIVATE).getString("anis_token", null));
            assertNull(a.getSharedPreferences("fox", Context.MODE_PRIVATE).getString("token", null));
            click(root, "Anis Max 1");
            assertFalse(ShadowAlertDialog.getLatestAlertDialog().isShowing());
            click(root, "الإعدادات");
            assertNotNull(find(root, "FoX FM"));
            assertNotNull(find(root, "Anis FM"));
            assertNotNull(find(root, "إزالة توكن Anis FM"));
        }
    }

    private static void disablePlaybackBinding() {
        android.app.Application app = RuntimeEnvironment.getApplication();
        Shadows.shadowOf(app).declareComponentUnbindable(new ComponentName(app, PlayerService.class));
    }

    private static void save(AlertDialog dialog, EditText edit, String input) {
        edit.setText(input);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        ShadowLooper.idleMainLooper();
    }

    private static TextView find(View view, String label) {
        if (view.getVisibility() != View.VISIBLE) return null;
        if (view instanceof TextView && label.contentEquals(((TextView) view).getText())) return (TextView)view;
        if (view instanceof ViewGroup) for (int i = 0; i < ((ViewGroup)view).getChildCount(); i++) {
            TextView t = find(((ViewGroup)view).getChildAt(i), label);
            if (t != null) return t;
        }
        return null;
    }

    private static EditText edit(View view) {
        if (view instanceof EditText) return (EditText)view;
        if (view instanceof ViewGroup) for (int i = 0; i < ((ViewGroup)view).getChildCount(); i++) {
            EditText e = edit(((ViewGroup)view).getChildAt(i));
            if (e != null) return e;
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
        if (v instanceof TextView && label.contentEquals(((TextView)v).getText())) {
            View target = v;
            while (!target.isClickable() && target.getParent() instanceof View) target = (View)target.getParent();
            if (target.isClickable()) return target;
        }
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup)v).getChildCount(); i++) {
            View found = clickable(((ViewGroup)v).getChildAt(i), label);
            if (found != null) return found;
        }
        return null;
    }

    private static void capture(View root, String name, int width, int height) throws Exception {
        String path = System.getProperty("previewDir");
        if (path == null) return;
        root.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, width, height);
        Bitmap bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        root.draw(new Canvas(bmp));
        try (FileOutputStream out = new FileOutputStream(new File(path, name + ".png"))) {
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out);
        } finally { bmp.recycle(); }
    }
}
