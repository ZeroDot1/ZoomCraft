/* Copyright (C) 2026 ZeroDot1. SPDX-License-Identifier: AGPL-3.0-or-later. */
package org.zerodot1.zoomcraft;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/** Local reading aid drawn above the preview, never included in media exports. */
final class ReadingGuideView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private boolean enabled, dimOutside = true;
    private float position = .5f, height = .16f;
    private int color = 0xffbaff00;

    ReadingGuideView(Context context) {
        super(context);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        setClickable(false);
    }

    void update(boolean enabled, float position, float height, int color, boolean dimOutside) {
        this.enabled = enabled;
        this.dimOutside = dimOutside;
        this.position = Math.max(0, Math.min(1, position));
        this.height = Math.max(.04f, Math.min(1, height));
        this.color = color;
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        if (!enabled) return;
        GuideBounds bounds = GuideBounds.of(position, height);
        float top = getHeight() * bounds.top();
        float bottom = getHeight() * bounds.bottom();
        if (dimOutside) {
            paint.setColor(0x99000000);
            canvas.drawRect(0, 0, getWidth(), top, paint);
            canvas.drawRect(0, bottom, getWidth(), getHeight(), paint);
        }
        paint.setColor(color);
        paint.setStrokeWidth(Math.max(2, getResources().getDisplayMetrics().density * 2));
        canvas.drawLine(0, top, getWidth(), top, paint);
        canvas.drawLine(0, bottom, getWidth(), bottom, paint);
    }
}
