package cc.vulpfm.app;

import android.app.AlertDialog;
import android.content.Context;
import android.content.ComponentName;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.shadows.ShadowAlertDialog;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import java.io.File;
import java.io.FileOutputStream;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34, qualifiers="ar-rSA-w390dp-h740dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class RadioCatalogTest {
    @Test public void catalogAssetParsesAndInvalidAddressesAreRejected() throws Exception {
        Context ctx=RuntimeEnvironment.getApplication();
        java.io.InputStream in=ctx.getAssets().open("radio-catalog.json");
        java.io.ByteArrayOutputStream bo=new java.io.ByteArrayOutputStream();
        byte[] buf=new byte[4096]; int n;
        while((n=in.read(buf))>0) bo.write(buf,0,n);
        in.close();
        RadioCatalog.Snapshot data=RadioCatalog.parse(bo.toString("UTF-8"));
        assertEquals(50,data.category(0).size());
        assertEquals(10,data.category(1).size());
        assertEquals(25,data.category(2).size());
        assertEquals(15,data.category(3).size());
        assertEquals(60,data.category(4).size());
        assertEquals(50,data.category(5).size());
        assertEquals(11,data.category(6).size());
        assertEquals(30,data.category(7).size());
        assertEquals("إبراهيم الأخضر", data.entries.get(0).name);
        assertEquals(2, data.entries.get(0).urls.size());
        assertEquals(5, RadioCatalog.categoryIndex("unknown-category"));
        assertEquals(5, RadioCatalog.categoryIndex("other"));
        assertEquals(29,Channels.NAMES.length);
        assertFalse(RadioCatalog.validLink("https://vulpfm.cc/live1"));
        assertFalse(RadioCatalog.validLink("https://example.org/radio?key=synthetic"));
        assertTrue(RadioCatalog.validLink("http://example.org/radio"));
        assertFalse(RadioCatalog.validLink("https://127.0.0.1/radio"));
        assertTrue(RadioCatalog.validLink("https://example.org/radio"));
        assertTrue(RadioCatalog.validLink("https://stream.example.org:8030/live"));
        assertEquals(251,RadioCatalog.parse(data.json()).entries.size());
    }
    @Test public void stationNamesFollowAppLanguage() throws Exception {
        String raw = "{\"revision\":1,\"stations\":[{\"id\":\"x-1\",\"name\":\"Legacy\",\"nameAr\":\"\u0639\u0631\u0628\u064a\",\"nameEn\":\"English\",\"category\":\"general\",\"kind\":\"stream\",\"urls\":[\"http://example.org/radio\"]}]}";
        RadioCatalog.Entry e = RadioCatalog.parse(raw).entries.get(0);
        assertEquals("\u0639\u0631\u0628\u064a", e.displayName(false));
        assertEquals("English", e.displayName(true));
    }
    @Test public void settingsTabHasNoHiddenAdminScreen() throws Exception {
        android.app.Application ctx=RuntimeEnvironment.getApplication();
        ctx.getSharedPreferences("fox",Context.MODE_PRIVATE).edit().clear().apply();
        Shadows.shadowOf(ctx).declareComponentUnbindable(new ComponentName(ctx,PlayerService.class));
        try(ActivityController<MainActivity> controller=Robolectric.buildActivity(MainActivity.class)) {
            MainActivity a=controller.setup().get();
            View root=a.findViewById(android.R.id.content);
            View settings=find(root,"الإعدادات",false);
            assertNotNull(settings);
            while (!settings.isClickable() && settings.getParent() instanceof View) settings=(View)settings.getParent();
            assertTrue(settings.performClick());
            assertNotNull(find(root,"تغيير التوكن",false));
            assertNull(ShadowAlertDialog.getLatestAlertDialog());
        }
    }
    private static View find(View v,String label,boolean description) {
        if(v.getVisibility()!=View.VISIBLE) return null;
        if(description ? label.contentEquals(v.getContentDescription()==null?"":v.getContentDescription())
            : (v instanceof TextView && label.contentEquals(((TextView)v).getText()))) return v;
        if(v instanceof ViewGroup) for(int i=0;i<((ViewGroup)v).getChildCount();i++) {
            View child=find(((ViewGroup)v).getChildAt(i),label,description);
            if(child!=null)return child;
        }
        return null;
    }
    private static void capture(View root,String name,int width,int height) throws Exception {
        String path=System.getProperty("previewDir"); if(path==null)return;
        root.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(height,View.MeasureSpec.EXACTLY));
        root.layout(0,0,width,height);
        Bitmap bmp=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888); root.draw(new Canvas(bmp));
        try(FileOutputStream out=new FileOutputStream(new File(path,name+".png"))) { bmp.compress(Bitmap.CompressFormat.PNG,100,out); }
        finally { bmp.recycle(); }
    }
}
