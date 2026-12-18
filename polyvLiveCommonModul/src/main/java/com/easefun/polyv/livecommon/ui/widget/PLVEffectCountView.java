package com.easefun.polyv.livecommon.ui.widget;

import android.content.Context;
import android.graphics.Rect;
import android.widget.TextView;

/** 按数字字形的实际边界测量，避免系统斜体字体超出 advance 后被 TextView 裁剪。 */
public class PLVEffectCountView extends TextView {
    private final Rect glyphBounds = new Rect();

    public PLVEffectCountView(Context context) {
        super(context);
        setSingleLine();
        setIncludeFontPadding(true);
    }

    @Override protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        String value = getText().toString();
        getPaint().getTextBounds(value, 0, value.length(), glyphBounds);
        // 内边距本身不能扩展文字裁剪区；最小宽度须同时覆盖 advance 和实际字形。
        int left = Math.max(0, -glyphBounds.left);
        if (getPaddingLeft() != left) {
            setPadding(left, getPaddingTop(), getPaddingRight(), getPaddingBottom());
        }
        int width = (int) Math.ceil(Math.max(getPaint().measureText(value), glyphBounds.right))
                + getPaddingLeft() + getPaddingRight() + 1;
        if (getMinWidth() != width) { setMinWidth(width); }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
    }
}
