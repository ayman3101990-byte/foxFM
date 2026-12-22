package cc.vulpfm.app;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

/**
 * Minimal pull-to-refresh container with no extra library.
 * Wrap one scrollable child; dragging down while the child is at its top reveals a small header
 * and releasing past the threshold runs the listener. Call {@link #finishRefresh()} when the
 * refresh work is done (a safety timeout also ends it after 45 s).
 */
final class PullRefreshLayout extends FrameLayout {
    interface OnRefreshListener { void onRefresh(); }

    private final int headerPx, triggerPx, maxPullPx, slop;
    private final FrameLayout headerView;
    private final ProgressBar spinner;
    private final TextView label;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private OnRefreshListener listener;
    private View content;
    private boolean refreshing, dragging;
    private float downY, pull;

    private final Runnable timeout = new Runnable() {
        @Override public void run() { if (refreshing) finishRefresh(); }
    };

    PullRefreshLayout(Context context) { this(context, null); }

    PullRefreshLayout(Context context, AttributeSet attrs) {
        super(context, attrs);
        float d = Ui.density(context);
        headerPx = (int) (54 * d + .5f);
        triggerPx = (int) (60 * d + .5f);
        maxPullPx = (int) (112 * d + .5f);
        slop = ViewConfiguration.get(context).getScaledTouchSlop();
        setClipChildren(true);

        headerView = new FrameLayout(context);
        headerView.setAlpha(0f);
        headerView.setTranslationY(-headerPx);
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);
        row.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        GradientDrawable pill = new GradientDrawable();
        pill.setCornerRadius(18 * d);
        pill.setColor(0xCC121212);
        row.setBackground(pill);
        row.setPadding((int) (12 * d), (int) (6 * d), (int) (14 * d), (int) (6 * d));
        spinner = new ProgressBar(context, null, android.R.attr.progressBarStyleSmall);
        spinner.setIndeterminate(true);
        spinner.setVisibility(View.GONE);
        int sp = (int) (18 * d);
        row.addView(spinner, new LinearLayout.LayoutParams(sp, sp));
        label = new TextView(context);
        label.setTextColor(Color.WHITE);
        Ui.textSize(label, 12f);
        label.setText(Lang.t(context, "pullRefresh"));
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(-2, -2);
        llp.leftMargin = (int) (7 * d);
        row.addView(label, llp);
        FrameLayout.LayoutParams rlp = new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER);
        headerView.addView(row, rlp);
        super.addView(headerView, new FrameLayout.LayoutParams(-1, headerPx, Gravity.TOP));
    }

    @Override public void onViewAdded(View child) {
        super.onViewAdded(child);
        if (child != headerView) content = child;
    }

    void setOnRefreshListener(OnRefreshListener l) { listener = l; }
    boolean isRefreshing() { return refreshing; }

    private boolean canChildScrollUp() {
        return content != null && content.canScrollVertically(-1);
    }

    @Override public boolean onInterceptTouchEvent(MotionEvent ev) {
        if (refreshing) return false;
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downY = ev.getY();
                dragging = false;
                pull = 0;
                break;
            case MotionEvent.ACTION_MOVE:
                float dy = ev.getY() - downY;
                if (dy > slop && !canChildScrollUp()) {
                    dragging = true;
                    downY = ev.getY() - slop;
                    return true;
                }
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                dragging = false;
                break;
        }
        return false;
    }

    @Override public boolean onTouchEvent(MotionEvent ev) {
        if (refreshing) return true;
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downY = ev.getY();
                return true;
            case MotionEvent.ACTION_MOVE:
                float raw = Math.max(0f, ev.getY() - downY);
                pull = Math.min(maxPullPx, raw * 0.62f);
                applyPull();
                label.setText(Lang.t(getContext(), pull >= triggerPx ? "releaseRefresh" : "pullRefresh"));
                return true;
            case MotionEvent.ACTION_UP:
                if (pull >= triggerPx) startRefresh();
                else animateBack();
                dragging = false;
                return true;
            case MotionEvent.ACTION_CANCEL:
                animateBack();
                dragging = false;
                return true;
        }
        return super.onTouchEvent(ev);
    }

    private void applyPull() {
        float p = Math.max(0f, Math.min(maxPullPx, pull));
        float shown = Math.min(headerPx, p);
        headerView.setTranslationY(-headerPx + shown);
        headerView.setAlpha(Math.min(1f, p / Math.max(1f, triggerPx * 0.7f)));
        if (content != null) content.setTranslationY(p);
    }

    private void startRefresh() {
        refreshing = true;
        spinner.setVisibility(View.VISIBLE);
        label.setText(Lang.t(getContext(), "refreshing"));
        if (content != null) {
            content.animate().translationY(headerPx).setDuration(140).start();
        }
        headerView.animate().translationY(0f).alpha(1f).setDuration(140).start();
        handler.removeCallbacks(timeout);
        handler.postDelayed(timeout, 45_000L);
        if (listener != null) listener.onRefresh();
    }

    private void animateBack() {
        pull = 0f;
        headerView.animate().translationY(-headerPx).alpha(0f).setDuration(170).start();
        if (content != null) content.animate().translationY(0f).setDuration(170).start();
        label.setText(Lang.t(getContext(), "pullRefresh"));
    }

    void finishRefresh() {
        if (!refreshing) return;
        refreshing = false;
        handler.removeCallbacks(timeout);
        spinner.setVisibility(View.GONE);
        pull = 0f;
        headerView.animate().translationY(-headerPx).alpha(0f).setDuration(170).start();
        if (content != null) content.animate().translationY(0f).setDuration(170).start();
        label.setText(Lang.t(getContext(), "pullRefresh"));
    }
}
