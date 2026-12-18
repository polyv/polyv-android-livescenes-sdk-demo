package com.easefun.polyv.livecommon.module.modules.chatroom.atmosphere;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.easefun.polyv.livecommon.module.utils.span.PLVTextFaceLoader;
import com.easefun.polyv.livecommon.ui.widget.PLVEffectCountView;
import com.opensource.svgaplayer.SVGAImageView;
import com.opensource.svgaplayer.SVGAParser;
import com.opensource.svgaplayer.SVGAVideoEntity;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 透明浮层，仅 +1 按钮响应点击；多个宿主共享 presenter 的评论氛围状态。 */
public class PLVCommentAtmosphereView extends FrameLayout implements PLVCommentAtmosphere.Display {
    public interface Actions {
        boolean isChatVisible();
        boolean canSend();
        void send(String text);
        default void onCardVisibilityChanged(boolean showing) { }
    }

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final View mask;
    private final LinearLayout card;
    private final TextView content;
    private final TextView count;
    private final TextView plus;
    private final SVGAImageView flame;
    private PLVCommentAtmosphere atmosphere;
    private Actions actions;
    private PLVCommentAtmosphere.Item renderedItem;
    private String fullText;
    private long displayedCount;
    private long refreshAt;
    private boolean leaving;
    private boolean renderedVisible;
    private boolean maskEnabled;
    private int maxCardWidth = Integer.MAX_VALUE;
    private static JSONObject entities;
    private static final Pattern ENTITY = Pattern.compile("&(#(?:[xX][0-9a-fA-F]+|[0-9]+)|[a-zA-Z][a-zA-Z0-9]+);");

    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            if (atmosphere != null) {
                onChanged();
            }
            handler.postDelayed(this, 100);
        }
    };

    public PLVCommentAtmosphereView(Context context) { this(context, null); }
    public PLVCommentAtmosphereView(Context context, AttributeSet attrs) {
        super(context, attrs);
        setClipChildren(false);
        mask = new View(context);
        mask.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xF5202127, 0xCC202127, 0x00202127}));
        addView(mask, new FrameLayout.LayoutParams(-1, -1));
        mask.setVisibility(GONE);
        card = new LinearLayout(context);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setClipChildren(false);
        card.setClipToPadding(false);
        card.setPadding(dp(8), 0, dp(6), 0);
        GradientDrawable background = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0x99FF8934, 0x66FF9634});
        background.setCornerRadius(dp(13));
        card.setBackground(background);
        card.setMinimumHeight(dp(26));
        addView(card, new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.START));
        card.setVisibility(GONE);
        flame = new SVGAImageView(context);
        flame.setLoops(0);
        card.addView(flame, new LinearLayout.LayoutParams(dp(20), dp(20)));
        content = label(14);
        content.setSingleLine();
        content.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(-2, -2);
        textParams.leftMargin = dp(4);
        card.addView(content, textParams);
        plus = label(14);
        plus.setText("+1");
        plus.setContentDescription("+1");
        plus.setTextColor(0xFFFF9634);
        plus.setGravity(Gravity.CENTER);
        plus.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        GradientDrawable button = new GradientDrawable();
        button.setColor(0xFFFFF5F7);
        button.setCornerRadius(dp(10));
        plus.setBackground(button);
        plus.setMinimumHeight(dp(20));
        LinearLayout.LayoutParams buttonParams = new LinearLayout.LayoutParams(dp(32), -2);
        buttonParams.leftMargin = dp(4);
        card.addView(plus, buttonParams);
        count = new PLVEffectCountView(context);
        count.setTextSize(18);
        count.setTextColor(Color.WHITE);
        count.setTypeface(Typeface.DEFAULT, Typeface.BOLD_ITALIC);
        // 为计数放大动画保留空间，文字本身的裁剪边界由 PLVEffectCountView 处理。
        count.setPadding(0, 0, (int) Math.ceil(count.getTextSize() * 0.25f), 0);
        LinearLayout.LayoutParams countParams = new LinearLayout.LayoutParams(-2, -2);
        countParams.leftMargin = dp(4);
        card.addView(count, countParams);
        plus.setOnClickListener(v -> {
            if (atmosphere != null && atmosphere.canSend() && actions != null && actions.canSend()
                    && fullText != null && !fullText.isEmpty()) { actions.send(fullText); }
        });
        new SVGAParser(context.getApplicationContext()).decodeFromAssets(
                "comment-atmosphere/comment-atmosphere-flame.svga", new SVGAParser.ParseCompletion() {
                    @Override public void onComplete(SVGAVideoEntity entity) {
                        handler.post(() -> { flame.setVideoItem(entity); if (isVisible() && renderedItem != null) { flame.startAnimation(); } });
                    }
                    @Override public void onError() { }
                }, null);
    }

    private TextView label(int size) {
        TextView label = new TextView(getContext());
        label.setTextSize(size);
        label.setTextColor(Color.WHITE);
        label.setIncludeFontPadding(false);
        return label;
    }
    private int dp(float value) { return Math.round(value * getResources().getDisplayMetrics().density); }

    public void bind(PLVCommentAtmosphere atmosphere, Actions actions) {
        if (this.atmosphere != null) { this.atmosphere.removeDisplay(this); }
        this.atmosphere = atmosphere;
        this.actions = actions;
        if (isAttachedToWindow()) { atmosphere.addDisplay(this); }
    }

    public void setMaxCardWidth(int widthDp) { maxCardWidth = dp(widthDp); requestLayout(); }

    public boolean isCardShowing() { return renderedVisible; }

    public void setMaskEnabled(boolean enabled) {
        maskEnabled = enabled;
        FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) card.getLayoutParams();
        params.leftMargin = enabled ? dp(12) : 0;
        params.topMargin = enabled ? dp(12) : 0;
        card.setLayoutParams(params);
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (atmosphere != null) { atmosphere.addDisplay(this); }
        handler.removeCallbacks(ticker);
        handler.post(ticker);
    }
    @Override protected void onDetachedFromWindow() {
        handler.removeCallbacks(ticker);
        flame.stopAnimation();
        if (atmosphere != null) { atmosphere.removeDisplay(this); }
        super.onDetachedFromWindow();
    }
    private boolean isVisible() {
        if (!isShown() || actions == null || !actions.isChatVisible()) { return false; }
        for (View view = this; view != null; view = view.getParent() instanceof View ? (View) view.getParent() : null) {
            if (view.getAlpha() <= 0.01f) { return false; }
        }
        return getGlobalVisibleRect(new Rect());
    }

    @Override public void onChanged() {
        if (atmosphere == null) { return; }
        PLVCommentAtmosphere.Item item = atmosphere.getCurrent();
        boolean showing = item != null && actions != null && actions.isChatVisible();
        if (renderedVisible != showing) {
            renderedVisible = showing;
            if (actions != null) { actions.onCardVisibilityChanged(showing); }
        }
        card.setVisibility(showing ? VISIBLE : GONE);
        mask.setVisibility(maskEnabled && showing ? VISIBLE : GONE);
        if (item != renderedItem) {
            renderedItem = item;
            leaving = false;
            refreshAt = 0;
            card.animate().cancel();
            mask.animate().cancel();
            if (item == null) { flame.stopAnimation(); return; }
            fullText = decodeText(item.content);
            int end = fullText.offsetByCodePoints(0, Math.min(20, fullText.codePointCount(0, fullText.length())));
            String shortText = fullText.substring(0, end) + (end < fullText.length() ? "…" : "");
            content.setText(PLVTextFaceLoader.messageToSpan(shortText, dp(16), getContext()));
            updateCount(false);
            card.setAlpha(0);
            card.setTranslationX(-dp(28));
            card.animate().alpha(1).translationX(0).setDuration(300).start();
            mask.setAlpha(1);
            flame.startAnimation();
        } else if (item != null && !leaving && displayedCount != item.count) {
            if (atmosphere.getElapsed() < 300) { updateCount(false); }
            else if (refreshAt == 0) { refreshAt = SystemClock.uptimeMillis() + 1000; }
        }
        if (item != null && !leaving && refreshAt > 0 && SystemClock.uptimeMillis() >= refreshAt) { updateCount(true); refreshAt = 0; }
        if (item != null && !leaving && atmosphere.getElapsed() >= 9700) {
            leaving = true;
            card.animate().alpha(0).translationX(dp(24)).setDuration(300).start();
            mask.animate().alpha(0).setDuration(300).start();
        }
        if (!isVisible()) { flame.stopAnimation(); }
        else if (item != null && !flame.isAnimating()) { flame.startAnimation(); }
    }

    private void updateCount(boolean animate) {
        displayedCount = renderedItem.count;
        count.setText(displayedCount > 999 ? "×999+" : "×" + displayedCount);
        requestLayout();
        if (animate) {
            count.animate().cancel();
            count.setScaleX(1.2f); count.setScaleY(1.2f);
            count.animate().scaleX(1).scaleY(1).setDuration(150).start();
        }
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        // 数字、火焰和按钮先按实际尺寸占位，评论只使用剩余宽度。
        int available = MeasureSpec.getMode(widthSpec) == MeasureSpec.UNSPECIFIED
                ? maxCardWidth : Math.min(MeasureSpec.getSize(widthSpec), maxCardWidth);
        FrameLayout.LayoutParams cardParams = (FrameLayout.LayoutParams) card.getLayoutParams();
        int remaining = available - getPaddingLeft() - getPaddingRight()
                - cardParams.leftMargin - cardParams.rightMargin - card.getPaddingLeft() - card.getPaddingRight();
        for (View child : new View[]{flame, plus, count}) {
            LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) child.getLayoutParams();
            int childWidthSpec = params.width >= 0 && child != count
                    ? MeasureSpec.makeMeasureSpec(params.width, MeasureSpec.EXACTLY)
                    : MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED);
            child.measure(childWidthSpec, MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
            remaining -= child.getMeasuredWidth() + params.leftMargin + params.rightMargin;
        }
        LinearLayout.LayoutParams textParams = (LinearLayout.LayoutParams) content.getLayoutParams();
        int contentWidth = Math.max(0, remaining - textParams.leftMargin - textParams.rightMargin);
        if (content.getMaxWidth() != contentWidth) { content.setMaxWidth(contentWidth); }
        super.onMeasure(widthSpec, heightSpec);
    }

    private String decodeText(String text) {
        if (entities == null) {
            try (InputStream input = getContext().getAssets().open("comment-atmosphere/html-entities.json")) {
                ByteArrayOutputStream output = new ByteArrayOutputStream();
                byte[] buffer = new byte[4096];
                int size;
                while ((size = input.read(buffer)) != -1) { output.write(buffer, 0, size); }
                entities = new JSONObject(output.toString("UTF-8"));
            } catch (Exception ignored) { entities = new JSONObject(); }
        }
        Matcher matcher = ENTITY.matcher(text);
        StringBuffer result = new StringBuffer();
        while (matcher.find()) {
            String name = matcher.group(1);
            String replacement = entities.optString(name, matcher.group());
            if (name.startsWith("#")) {
                try {
                    boolean hex = name.startsWith("#x") || name.startsWith("#X");
                    long value = Long.parseLong(name.substring(hex ? 2 : 1), hex ? 16 : 10);
                    replacement = value > 0 && value <= 0x10FFFF && !(value >= 0xD800 && value <= 0xDFFF)
                            ? new String(Character.toChars((int) value)) : "�";
                } catch (NumberFormatException ignored) { replacement = "�"; }
            }
            matcher.appendReplacement(result, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(result);
        return result.toString().replace("&nbsp;", " ");
    }
}
