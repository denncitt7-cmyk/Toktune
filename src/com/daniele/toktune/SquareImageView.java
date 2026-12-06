package com.daniele.toktune;

import android.content.Context;
import android.util.AttributeSet;
import android.widget.ImageView;

public class SquareImageView extends ImageView {
    public SquareImageView(Context c) { super(c); }
    public SquareImageView(Context c, AttributeSet a) { super(c, a); }

    @Override protected void onMeasure(int w, int h) {
        super.onMeasure(w, h);
        int size = Math.min(getMeasuredWidth(), (int) (getResources().getDisplayMetrics().heightPixels * 0.42f));
        setMeasuredDimension(size, size);
    }
}
