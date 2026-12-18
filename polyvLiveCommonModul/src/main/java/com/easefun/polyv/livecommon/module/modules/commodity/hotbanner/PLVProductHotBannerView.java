package com.easefun.polyv.livecommon.module.modules.commodity.hotbanner;

import android.content.Context;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import android.widget.Toast;
import com.easefun.polyv.livecommon.R;
import com.easefun.polyv.livecommon.ui.widget.PLVEffectCountView;
import com.easefun.polyv.livecommon.module.data.IPLVLiveRoomDataManager;
import com.easefun.polyv.livecommon.module.utils.imageloader.PLVImageLoader;
import com.plv.livescenes.model.PLVLiveClassDetailVO;
import com.plv.livescenes.socket.PLVSocketWrapper;
import com.plv.socket.event.commodity.PLVProductContentBean;
import com.opensource.svgaplayer.*;
import org.json.JSONObject;

/** 聊天区浮层；仅卡片接收点击，不占用消息条目。 */
public class PLVProductHotBannerView extends FrameLayout {
    public interface Actions {
        boolean isChatVisible();
        void openProduct(PLVProductContentBean product);
        void onVisibilityChanged(boolean showing);
    }
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final LinearLayout card;
    private final LinearLayout text;
    private final ImageView cover;
    private final TextView name, tip, count, arrow;
    private final SVGAImageView flame;
    private PLVProductHotBannerManager manager;
    private IPLVLiveRoomDataManager room;
    private Actions actions;
    private PLVProductHotBannerController.State state;
    private boolean buying;
    private final Runnable ticker = new Runnable() {
        @Override public void run() { updateVisibility(); handler.postDelayed(this, 100); }
    };
    public PLVProductHotBannerView(Context context) { this(context, null); }
    public PLVProductHotBannerView(Context context, AttributeSet attrs) {
        super(context, attrs);
        setClipChildren(false);
        setClipToPadding(false);
        card = new LinearLayout(context); card.setGravity(Gravity.CENTER_VERTICAL); card.setPadding(dp(6), dp(6), dp(8), dp(6));
        card.setClipChildren(false); card.setClipToPadding(false);
        GradientDrawable background = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{0x80FF9310,0x80FF9310,0x4DFF9310});
        background.setCornerRadius(dp(8)); card.setBackground(background);
        card.setMinimumHeight(dp(60));
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(-2, -2, Gravity.START | Gravity.TOP); params.leftMargin = dp(12);
        addView(card, params); card.setVisibility(INVISIBLE); card.setOnClickListener(v -> buy());
        cover = new ImageView(context); cover.setScaleType(ImageView.ScaleType.CENTER_CROP); card.addView(cover, new LinearLayout.LayoutParams(dp(48), dp(48)));
        text = new LinearLayout(context); text.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(0, -2, 1); textParams.leftMargin = dp(6); card.addView(text, textParams);
        text.setClipChildren(false); text.setClipToPadding(false);
        name = label(14); name.setSingleLine(); name.setEllipsize(TextUtils.TruncateAt.END); text.addView(name);
        LinearLayout heat = new LinearLayout(context); heat.setGravity(Gravity.CENTER_VERTICAL); text.addView(heat);
        heat.setClipChildren(false); heat.setClipToPadding(false);
        flame = new SVGAImageView(context); flame.setLoops(0); heat.addView(flame, new LinearLayout.LayoutParams(dp(16), dp(16)));
        tip = label(12); tip.setSingleLine(); tip.setEllipsize(TextUtils.TruncateAt.END); heat.addView(tip, new LinearLayout.LayoutParams(-2, -2));
        count = new PLVEffectCountView(context);
        count.setTextSize(18);
        count.setTextColor(0xFFFFFFFF);
        count.setTypeface(Typeface.DEFAULT, Typeface.BOLD_ITALIC);
        heat.addView(count);
        arrow = label(22); arrow.setText("›"); arrow.setGravity(Gravity.CENTER); card.addView(arrow, new LinearLayout.LayoutParams(dp(22), -1));
        new SVGAParser(context.getApplicationContext()).decodeFromAssets("product-hot-banner/product-hot-banner-flame.svga", new SVGAParser.ParseCompletion() {
            @Override public void onComplete(SVGAVideoEntity entity) { handler.post(() -> { flame.setVideoItem(entity); if (state != null) { flame.startAnimation(); } }); }
            @Override public void onError() { }
        }, null);
    }
    private TextView label(int sp) { TextView view = new TextView(getContext()); view.setTextColor(0xFFFFFFFF); view.setTextSize(sp); view.setIncludeFontPadding(false); return view; }
    private int dp(float value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    public boolean isShowingBanner() { return state != null; }
    public void bind(IPLVLiveRoomDataManager room, Actions actions) {
        if (manager != null) { return; } this.room = room; this.actions = actions;
        manager = new PLVProductHotBannerManager(getContext(), room, this::render);
        handler.removeCallbacks(ticker); if (isAttachedToWindow()) { handler.post(ticker); }
    }
    private void updateVisibility() {
        if (manager == null) { return; }
        // 首次布局前不领取热榜机会，也不把未布局误判为切换页面。
        if (getWidth() == 0 || getHeight() == 0) { return; }
        boolean visible = isShown() && getWindowVisibility() == VISIBLE && getGlobalVisibleRect(new Rect())
                && actions != null && actions.isChatVisible();
        manager.setVisible(visible);
        if (!visible) { flame.stopAnimation(false); }
        else if (state != null && !flame.isAnimating()) { flame.startAnimation(); }
    }
    private void render(PLVProductHotBannerController.State value) {
        boolean wasShowing = state != null;
        boolean fresh = value != null && (state == null || state.displayId != value.displayId);
        state = value; card.setVisibility(value == null ? INVISIBLE : VISIBLE);
        if (value == null) { flame.stopAnimation(false); }
        else {
            name.setText(value.product.getName());
            String message = null;
            PLVLiveClassDetailVO.DataBean detail = manager.detail();
            PLVLiveClassDetailVO.DataBean.ProductHotEffectBean tips = detail == null ? null : detail.getProductHotEffectTips();
            if (tips != null) { message = value.product.isFinanceProduct() ? tips.getFinanceProductTips() : value.product.isPositionProduct() ? tips.getJobProductTips() : tips.getNormalProductTips(); }
            tip.setText(TextUtils.isEmpty(message) ? getResources().getString(R.string.plv_product_hot_banner_tip) : message);
            count.setText(" ×" + String.format(java.util.Locale.US, "%.0f", value.value));
            count.animate().cancel(); count.setAlpha(.4f); count.setTranslationY(dp(4)); count.animate().alpha(1).translationY(0).setDuration(300).start();
            card.setContentDescription(name.getText() + "，" + tip.getText() + count.getText());
            if (fresh) {
                cover.setImageDrawable(null); cover.setVisibility(TextUtils.isEmpty(value.product.getCover()) ? GONE : VISIBLE);
                if (cover.getVisibility() == VISIBLE) { PLVImageLoader.getInstance().loadImage(value.product.getCover(), cover); }
                flame.startAnimation();
            }
        }
        requestLayout();
        if (wasShowing != (value != null) && actions != null) { actions.onVisibilityChanged(value != null); }
    }
    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        int width = Math.min(dp(300), Math.max(0, MeasureSpec.getSize(widthSpec) - dp(24)));
        card.getLayoutParams().width = width;
        // 数字不参与剩余空间分配，提示语在剩余宽度内省略。
        count.measure(MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED),
                MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
        LinearLayout.LayoutParams textParams = (LinearLayout.LayoutParams) text.getLayoutParams();
        // 大字号、窄屏时优先保证完整计数，封面只使用剩余空间。
        int coverSize = Math.min(dp(48), Math.max(0, width - card.getPaddingLeft() - card.getPaddingRight()
                - arrow.getLayoutParams().width - textParams.leftMargin - textParams.rightMargin
                - flame.getLayoutParams().width - count.getMeasuredWidth()));
        cover.getLayoutParams().width = coverSize;
        cover.getLayoutParams().height = coverSize;
        int textWidth = width - card.getPaddingLeft() - card.getPaddingRight()
                - (cover.getVisibility() == GONE ? 0 : cover.getLayoutParams().width)
                - arrow.getLayoutParams().width - textParams.leftMargin - textParams.rightMargin;
        int tipWidth = Math.max(0, textWidth - flame.getLayoutParams().width - count.getMeasuredWidth());
        if (tip.getMaxWidth() != tipWidth) { tip.setMaxWidth(tipWidth); }
        super.onMeasure(widthSpec, heightSpec);
    }
    private void buy() {
        PLVProductHotBannerController.State current = state;
        if (current == null || buying || manager == null) { return; } buying = true;
        manager.product(current.product.getProductId(), product -> {
            buying = false;
            if (state == null || state.displayId != current.displayId || !isAttachedToWindow()) { return; }
            if (!manager.canBuy(product)) { Toast.makeText(getContext(), R.string.plv_product_hot_banner_unavailable, Toast.LENGTH_SHORT).show(); return; }
            if ((!"link".equals(product.getBuyType()) && !"inner".equals(product.getBuyType()) && !product.isPositionProduct())
                    || ("link".equals(product.getBuyType()) && !product.isPositionProduct() && TextUtils.isEmpty(product.getLinkByType()))) {
                Toast.makeText(getContext(), R.string.plv_product_hot_banner_unavailable, Toast.LENGTH_SHORT).show(); return;
            }
            if (manager.productClickEnabled()) {
                try {
                    JSONObject data = new JSONObject().put("nickName", room.getConfig().getUser().getViewerName())
                            .put("positionName", product.getName()).put("type", product.getProductType()).put("productId", product.getProductId());
                    PLVSocketWrapper.getInstance().emit("product", new JSONObject().put("EVENT", "PRODUCT_CLICK")
                            .put("roomId", room.getConfig().getChannelId()).put("data", data).toString());
                } catch (org.json.JSONException ignored) { }
            }
            manager.trackClick(product);
            if ("inner".equals(product.getBuyType()) && !product.isPositionProduct()) {
                Toast.makeText(getContext(), R.string.plv_product_hot_banner_inner, Toast.LENGTH_SHORT).show();
            } else { actions.openProduct(product); }
        });
    }
    public void destroy() { handler.removeCallbacks(ticker); if (manager != null) { manager.destroy(); manager = null; } }
    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); handler.removeCallbacks(ticker); handler.post(ticker); }
    @Override protected void onDetachedFromWindow() { handler.removeCallbacks(ticker); if (manager != null) { manager.setVisible(false); } super.onDetachedFromWindow(); }
}
