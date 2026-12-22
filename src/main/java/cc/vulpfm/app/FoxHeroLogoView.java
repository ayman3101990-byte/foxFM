package cc.vulpfm.app;

import android.content.Context;
import android.widget.ImageView;

/**
 * 1.39: the Fox FM logo in the Home header, between the clock pill and the «يستمع من» pill.
 *
 * <p>The logo is measured as a square taken from the width the layout gives it — the space
 * left between the two pills (they hug their content, the middle cell takes the remaining
 * width with a LinearLayout weight) — capped at the old big Home logo size (170dp). So it
 * grows with the screen, keeps its 1:1 aspect ratio, and never reaches either pill or the
 * card text below it.</p>
 */
public class FoxHeroLogoView extends ImageView {

    private static final float MAX_SIDE_DP = 170f;
    private final int maxSide;

    public FoxHeroLogoView(Context c) {
        super(c);
        maxSide = Ui.dp(c, MAX_SIDE_DP);
        setScaleType(ScaleType.FIT_CENTER);
        // Decorative mark; the pills and the card carry the content.
        setContentDescription("FoX FM");
    }

    @Override protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int mode = MeasureSpec.getMode(widthMeasureSpec);
        int w = MeasureSpec.getSize(widthMeasureSpec);
        int side;
        if (mode == MeasureSpec.UNSPECIFIED) {
            side = maxSide;
        } else {
            side = Math.min(w, maxSide);
        }
        if (side < 0) side = 0;
        setMeasuredDimension(side, side);
    }
}
