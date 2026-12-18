package com.easefun.polyv.livecommon.module.modules.chatroom.badge;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.support.annotation.NonNull;
import android.support.annotation.Nullable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.TextUtils;
import android.text.style.ReplacementSpan;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.request.target.SimpleTarget;
import com.bumptech.glide.request.transition.Transition;
import com.plv.socket.user.PLVAuthorizationBean;
import com.plv.socket.user.PLVUserLevel;

import java.lang.ref.WeakReference;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** 观看页标签的绘制和图片加载，用户资料解析及快照由 SDK 处理。 */
public final class PLVUserBadgeRenderer {
    private static final Map<View, Drawable> DEFAULT_BACKGROUNDS = new WeakHashMap<>();

    private PLVUserBadgeRenderer() {
    }

    public static SpannableStringBuilder prefix(View owner, String role, String actor,
                                               List<PLVUserLevel> levels, boolean dark) {
        return prefix(owner, role, actor, null, levels, dark);
    }

    public static SpannableStringBuilder prefix(View owner, String role, String actor,
                                               PLVAuthorizationBean authorization,
                                               List<PLVUserLevel> levels, boolean dark) {
        SpannableStringBuilder result = new SpannableStringBuilder();
        if (!TextUtils.isEmpty(actor)) {
            int background = color(authorization == null ? null
                    : authorization.getDisplayBackgroundColor(), actorColor(role));
            int foreground = color(authorization == null ? null
                    : authorization.getDisplayForegroundColor(), Color.WHITE);
            append(result, new Badge(owner, actor, null, background, dark, foreground));
        }
        return result.append(levels(owner, levels, dark));
    }

    public static SpannableStringBuilder levels(View owner, List<PLVUserLevel> levels, boolean dark) {
        SpannableStringBuilder result = new SpannableStringBuilder();
        for (PLVUserLevel level : PLVUserLevel.displayLevels(levels)) {
            append(result, new Badge(owner, level.getLevelName(), level.getLevelIcon(),
                    color(level.getLevelBgColor(), Color.TRANSPARENT), dark));
        }
        return result;
    }

    public static CharSequence decorate(TextView owner, CharSequence content, String role,
                                        String actor, List<PLVUserLevel> levels, boolean dark) {
        return decorate(owner, content, role, actor, null, levels, dark);
    }

    public static CharSequence decorate(TextView owner, CharSequence content, String role,
                                        String actor, PLVAuthorizationBean authorization,
                                        List<PLVUserLevel> levels, boolean dark) {
        return prefix(owner, role, actor, authorization, levels, dark)
                .append(content == null ? "" : content);
    }

    public static void applyEffectBackground(View view, List<PLVUserLevel> levels) {
        if (view == null) {
            return;
        }
        if (!DEFAULT_BACKGROUNDS.containsKey(view)) {
            DEFAULT_BACKGROUNDS.put(view, view.getBackground());
        }
        int rgb = color(PLVUserLevel.firstBackgroundColor(levels), Color.TRANSPARENT);
        if (rgb == Color.TRANSPARENT) {
            view.setBackground(DEFAULT_BACKGROUNDS.get(view));
            return;
        }
        GradientDrawable background = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{(rgb & 0x00FFFFFF) | 0x80000000, (rgb & 0x00FFFFFF) | 0x4D000000});
        background.setCornerRadius(16 * view.getResources().getDisplayMetrics().density);
        view.setBackground(background);
    }

    private static int actorColor(String role) {
        if ("teacher".equals(role)) {
            return 0xFF2987FF;
        } else if ("manager".equals(role)) {
            return 0xFF716AF7;
        } else if ("assistant".equals(role)) {
            return 0xFF04B888;
        } else if ("guest".equals(role)) {
            return 0xFFFF8165;
        }
        return 0xFFE27178;
    }

    private static int color(String raw, int fallback) {
        if (raw == null) {
            return fallback;
        }
        if (raw.matches("#[0-9a-fA-F]{3}")) {
            raw = "#" + raw.charAt(1) + raw.charAt(1) + raw.charAt(2) + raw.charAt(2)
                    + raw.charAt(3) + raw.charAt(3);
        }
        try {
            return Color.parseColor(raw);
        } catch (IllegalArgumentException ignored) {
            return fallback;
        }
    }

    private static void append(SpannableStringBuilder text, Badge badge) {
        int start = text.length();
        text.append('\uFFFC');
        text.setSpan(badge, start, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        text.append(' ');
    }

    private static void refreshLabels(View view, Badge badge) {
        if (view instanceof TextView) {
            TextView label = (TextView) view;
            CharSequence text = label.getText();
            if (text instanceof Spanned && ((Spanned) text).getSpanStart(badge) >= 0) {
                label.setText(text);
            }
        } else if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                refreshLabels(group.getChildAt(i), badge);
            }
        }
    }

    private static final class Badge extends ReplacementSpan {
        private final WeakReference<View> owner;
        private final String name;
        private final float density;
        private final TextPaint labelPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final Paint backgroundPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private Drawable icon;

        Badge(View view, String name, String iconUrl, int background, boolean dark) {
            this(view, name, iconUrl, background, dark, null);
        }

        Badge(View view, String name, String iconUrl, int background, boolean dark,
              Integer foreground) {
            owner = new WeakReference<>(view);
            this.name = name == null ? "" : name;
            density = view.getResources().getDisplayMetrics().density;
            labelPaint.setTextSize(9 * view.getResources().getDisplayMetrics().scaledDensity);
            labelPaint.setColor(foreground != null ? foreground
                    : background != Color.TRANSPARENT ? Color.WHITE
                    : dark ? 0x99FFFFFF : 0x66000000);
            backgroundPaint.setColor(background);
            loadIcon(view, iconUrl);
        }

        private void loadIcon(View view, String iconUrl) {
            if (TextUtils.isEmpty(iconUrl)) {
                return;
            }
            String url = iconUrl.startsWith("//") ? "https:" + iconUrl : iconUrl;
            if (!url.startsWith("https://") && !url.startsWith("http://")) {
                return;
            }
            Glide.with(view.getContext().getApplicationContext()).load(url)
                    .into(new SimpleTarget<Drawable>() {
                        @Override
                        public void onResourceReady(@NonNull Drawable resource,
                                                    @Nullable Transition<? super Drawable> transition) {
                            icon = resource;
                            View current = owner.get();
                            if (current != null) {
                                // 只刷新仍持有该 span 的文本，避免复用后的旧请求污染新消息。
                                refreshLabels(current, Badge.this);
                                current.requestLayout();
                                current.invalidate();
                            }
                        }
                    });
        }

        private float iconWidth() {
            return icon == null ? 0 : Math.min(110 * density,
                    12 * density * Math.max(1, icon.getIntrinsicWidth())
                            / Math.max(1, icon.getIntrinsicHeight()));
        }

        private float height() {
            return Math.max(14 * density, labelPaint.getFontSpacing() + 2 * density);
        }

        @Override
        public int getSize(@NonNull Paint paint, CharSequence text, int start, int end,
                           Paint.FontMetricsInt fm) {
            if (fm != null) {
                Paint.FontMetricsInt original = paint.getFontMetricsInt();
                float center = (original.ascent + original.descent) / 2f;
                fm.ascent = Math.min(original.ascent, (int) Math.floor(center - height() / 2));
                fm.descent = Math.max(original.descent, (int) Math.ceil(center + height() / 2));
                fm.top = fm.ascent;
                fm.bottom = fm.descent;
            }
            View view = owner.get();
            float maxWidth = view != null && view.getWidth() > 0 ? view.getWidth() : 300 * density;
            if (view instanceof TextView && ((TextView) view).getMaxWidth() > 0) {
                maxWidth = Math.min(maxWidth, ((TextView) view).getMaxWidth());
            }
            float width = 12 * density + iconWidth() + (icon == null ? 0 : 2 * density)
                    + labelPaint.measureText(name);
            return (int) Math.ceil(Math.min(maxWidth, width));
        }

        @Override
        public void draw(@NonNull Canvas canvas, CharSequence text, int start, int end,
                         float x, int top, int y, int bottom, @NonNull Paint paint) {
            float center = y + (paint.ascent() + paint.descent()) / 2;
            float width = getSize(paint, text, start, end, null);
            canvas.drawRoundRect(new RectF(x, center - height() / 2, x + width,
                    center + height() / 2), 7 * density, 7 * density, backgroundPaint);
            float left = x + 6 * density;
            if (icon != null && width > 12 * density) {
                float w = Math.min(iconWidth(), width - 12 * density);
                float h = 12 * density * w / Math.max(1, iconWidth());
                icon.setBounds((int) left, (int) (center - h / 2),
                        (int) (left + w), (int) (center + h / 2));
                icon.draw(canvas);
                left += w + 2 * density;
            }
            String fitted = TextUtils.ellipsize(name, labelPaint,
                    Math.max(0, x + width - left - 6 * density), TextUtils.TruncateAt.END).toString();
            canvas.drawText(fitted, left,
                    center - (labelPaint.ascent() + labelPaint.descent()) / 2, labelPaint);
        }
    }
}
