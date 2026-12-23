package ai.twolab.edition;

import android.content.Context;
import android.util.AttributeSet;
import android.widget.LinearLayout;

/** A column that stops growing at a comfortable line length on the inner display. */
public final class ReadingColumn extends LinearLayout {
    private static final int MAX_WIDTH_DP = 480;

    public ReadingColumn(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int max = Math.round(MAX_WIDTH_DP * getResources().getDisplayMetrics().density);
        if (MeasureSpec.getSize(widthSpec) > max) {
            widthSpec = MeasureSpec.makeMeasureSpec(max, MeasureSpec.EXACTLY);
        }
        super.onMeasure(widthSpec, heightSpec);
    }
}
