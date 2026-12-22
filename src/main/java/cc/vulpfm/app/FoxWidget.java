package cc.vulpfm.app;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.widget.RemoteViews;

/** Home-screen player widget: Fox logo, current channel, live/paused status,
 *  and prev / play-pause / next buttons that drive PlayerService directly.
 *  State is pushed by PlayerService (fox_widget prefs + refresh); onUpdate
 *  re-reads the same prefs, so the widget survives reboots and process death. */
public class FoxWidget extends AppWidgetProvider {

    @Override public void onUpdate(Context c, AppWidgetManager mgr, int[] ids) {
        for (int id : ids) updateOne(c, mgr, id);
    }

    public static void refresh(Context c) {
        AppWidgetManager mgr = AppWidgetManager.getInstance(c);
        int[] ids = mgr.getAppWidgetIds(new ComponentName(c, FoxWidget.class));
        if (ids == null || ids.length == 0) return;
        for (int id : ids) updateOne(c, mgr, id);
    }

    /** 10 -> "1", 15 -> "1.5", 20 -> "2.0", 25 -> "2.5", 5 -> "0.5". */
    private static String delayText(int tenths) {
        if (tenths == 10) return "1";
        return String.format(java.util.Locale.US, "%.1f", tenths / 10f);
    }

    private static void updateOne(Context c, AppWidgetManager mgr, int id) {
        SharedPreferences p = c.getSharedPreferences("fox_widget", Context.MODE_PRIVATE);
        int ch = p.getInt("ch", -1);
        boolean playing = p.getBoolean("playing", false);
        boolean buf = p.getBoolean("buf", false);
        int delay = p.getInt("delay", 0);
        String err = p.getString("err", null);

        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_player);

        String title, status;
        String nowTitle = p.getString("title", null);
        if (nowTitle != null && ch < 0) {
            // an external station from the «إذاعات» section is loaded
            title = nowTitle;
            status = err != null ? err
                    : buf ? Lang.t(c, "connecting")
                    : playing && delay > 0 ? Lang.t(c, "delayed") + " " + delayText(delay) + " " + Lang.t(c, "delayUnit")
                    : playing ? Lang.t(c, "live")
                    : Lang.t(c, "paused");
        } else if (ch >= 0 && ch < Channels.NAMES.length) {
            title = Channels.NAMES[ch];
            status = err != null ? err
                    : buf ? Lang.t(c, "connecting")
                    : playing && delay > 0 ? Lang.t(c, "delayed") + " " + delayText(delay) + " " + Lang.t(c, "delayUnit")
                    : playing ? Lang.t(c, "live")
                    : Lang.t(c, "paused");
        } else {
            title = c.getString(R.string.app_name);
            status = Lang.t(c, "pickChannel");
        }
        v.setTextViewText(R.id.wTitle, title);
        v.setTextViewText(R.id.wStatus, status);
        v.setImageViewResource(R.id.wPlay, playing ? R.drawable.ic_wid_pause : R.drawable.ic_wid_play);

        Intent open = new Intent(c, MainActivity.class);
        v.setOnClickPendingIntent(R.id.wRoot, PendingIntent.getActivity(
                c, 0, open, PendingIntent.FLAG_UPDATE_CURRENT | immutable()));

        v.setOnClickPendingIntent(R.id.wPrev, svc(c, 2, PlayerService.ACTION_W_PREV));
        v.setOnClickPendingIntent(R.id.wPlay, svc(c, 1, PlayerService.ACTION_W_TOGGLE));
        v.setOnClickPendingIntent(R.id.wNext, svc(c, 3, PlayerService.ACTION_W_NEXT));

        mgr.updateAppWidget(id, v);
    }

    private static PendingIntent svc(Context c, int req, String action) {
        Intent i = new Intent(c, PlayerService.class).setAction(action);
        if (Build.VERSION.SDK_INT >= 26) {
            return PendingIntent.getForegroundService(c, req, i,
                    PendingIntent.FLAG_UPDATE_CURRENT | immutable());
        }
        return PendingIntent.getService(c, req, i,
                PendingIntent.FLAG_UPDATE_CURRENT | immutable());
    }

    private static int immutable() {
        return Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0;
    }
}
