package com.radolyn.ayugram.ui;

import android.content.Context;
import android.view.View;

public class DummyView extends View {
    public DummyView(Context context) {
        super(context);
        setVisibility(GONE);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        setMeasuredDimension(0, 0);
    }
}
