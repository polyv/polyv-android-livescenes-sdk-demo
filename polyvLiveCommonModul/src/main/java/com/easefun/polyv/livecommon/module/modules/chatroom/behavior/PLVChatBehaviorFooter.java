package com.easefun.polyv.livecommon.module.modules.chatroom.behavior;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import androidx.recyclerview.widget.RecyclerView;
import android.text.Layout;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.view.View;
import android.view.ViewTreeObserver;

import com.easefun.polyv.livecommon.R;
import com.easefun.polyv.livecommon.module.data.IPLVLiveRoomDataManager;
import com.easefun.polyv.livecommon.module.modules.chatroom.badge.PLVUserBadgeRenderer;
import com.plv.livescenes.access.PLVChannelFeature;
import com.plv.livescenes.access.PLVChannelFeatureManager;
import com.plv.livescenes.chatroom.PLVViewerNameMaskMapper;

/** 使用列表末项的装饰空间承载提醒，不添加聊天消息，也不增加未读数。 */
public class PLVChatBehaviorFooter extends RecyclerView.ItemDecoration implements View.OnAttachStateChangeListener {
    public interface Style { boolean isLandscape(); }
    private final RecyclerView list;
    private final PLVChatBehaviorReminder reminder;
    private final IPLVLiveRoomDataManager room;
    private final boolean ecommerce;
    private final Style style;
    private final Object owner = new Object();
    private final TextPaint textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint background = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int reservedHeight;
    private PLVChatBehaviorReminder.Item lastItem;
    private PLVChatBehaviorReminder.Item badgeItem;
    private SpannableStringBuilder badgeLabels;
    private RecyclerView.Adapter<?> observedAdapter;
    private boolean refreshInsetsAfterLayout;
    private final RecyclerView.AdapterDataObserver adapterObserver = new RecyclerView.AdapterDataObserver() {
        @Override public void onChanged() { invalidateFooterInsets(); }
        @Override public void onItemRangeInserted(int start, int count) { invalidateFooterInsets(); }
        @Override public void onItemRangeRemoved(int start, int count) { invalidateFooterInsets(); }
        @Override public void onItemRangeMoved(int from, int to, int count) { invalidateFooterInsets(); }
    };
    private final ViewTreeObserver.OnPreDrawListener revealFooter = new ViewTreeObserver.OnPreDrawListener() {
        @Override public boolean onPreDraw() {
            cancelReveal();
            RecyclerView.LayoutManager manager = list.getLayoutManager();
            if (manager != null && list.getAdapter() != null && reminder.getCurrent() != null) {
                View last = manager.findViewByPosition(list.getAdapter().getItemCount() - 1);
                if (last != null) {
                    int end = manager.getDecoratedBottom(last)
                            + ((RecyclerView.LayoutParams) last.getLayoutParams()).bottomMargin;
                    list.scrollBy(0, Math.max(0, end - (list.getHeight() - list.getPaddingBottom())));
                }
            }
            return true;
        }
    };
    private final Runnable updater = new Runnable() {
        @Override public void run() {
            update();
            list.postDelayed(this, 100);
        }
    };

    public PLVChatBehaviorFooter(RecyclerView list, PLVChatBehaviorReminder reminder,
                                 IPLVLiveRoomDataManager room, boolean ecommerce, Style style) {
        this.list = list; this.reminder = reminder; this.room = room;
        this.ecommerce = ecommerce; this.style = style;
        background.setColor(0x33000000);
        list.addOnAttachStateChangeListener(this);
        ensureDecoration();
        observeAdapter();
        if (list.isAttachedToWindow()) { onViewAttachedToWindow(list); }
    }

    public void ensureDecoration() {
        for (int i = 0; i < list.getItemDecorationCount(); i++) {
            if (list.getItemDecorationAt(i) == this) { return; }
        }
        list.addItemDecoration(this);
    }

    @Override public void onViewAttachedToWindow(View view) {
        observeAdapter();
        invalidateFooterInsets();
        list.removeCallbacks(updater);
        list.post(updater);
    }
    @Override public void onViewDetachedFromWindow(View view) {
        stopObservingAdapter();
        cancelReveal();
        list.removeCallbacks(updater);
        reminder.setVisible(owner, false);
    }
    public void dispose() {
        stopObservingAdapter();
        cancelReveal();
        list.removeCallbacks(updater);
        list.removeOnAttachStateChangeListener(this);
        list.removeItemDecoration(this);
        reminder.setVisible(owner, false);
    }
    private float dp(float value) { return value * list.getResources().getDisplayMetrics().density; }
    private boolean portrait() { return !ecommerce && !style.isLandscape(); }
    private void configurePaint() {
        textPaint.setTextSize((ecommerce ? 12 : portrait() ? 16 : 14)
                * list.getResources().getDisplayMetrics().scaledDensity);
    }
    private void update() {
        observeAdapter();
        if (refreshInsetsAfterLayout && !list.isComputingLayout()) {
            refreshInsetsAfterLayout = false;
            list.invalidateItemDecorations();
        }
        boolean visible = room.getConfig().isLive() && list.isShown()
                && list.getWindowVisibility() == View.VISIBLE && list.getGlobalVisibleRect(new Rect());
        reminder.setVisible(owner, visible);
        boolean atBottom = !list.canScrollVertically(1);
        configurePaint();
        PLVChatBehaviorReminder.Item item = reminder.getCurrent();
        boolean newReminder = item != lastItem;
        lastItem = item;
        boolean hasItem = visible && reminder.isHistoryReady() && item != null;
        int wanted = hasItem && (atBottom || reservedHeight > 0)
                ? (int) Math.ceil(textPaint.getFontSpacing() + dp(portrait() ? 21 : 13)) : 0;
        // 浏览历史期间保留已分配空间，防止提醒变化推动历史消息。
        if (!atBottom && visible && reservedHeight > 0) { wanted = reservedHeight; }
        boolean footerAdded = wanted > 0 && reservedHeight == 0;
        if (wanted != reservedHeight && !list.isComputingLayout()) {
            reservedHeight = wanted;
            list.invalidateItemDecorations();
        }
        if (!hasItem) { cancelReveal(); }
        if ((newReminder || footerAdded) && hasItem && atBottom) {
            // 仅当新提醒到来前已在底部时，在这次布局完成后补滚到底部一次。
            cancelReveal();
            list.getViewTreeObserver().addOnPreDrawListener(revealFooter);
        }
        list.invalidate();
    }
    private void cancelReveal() {
        ViewTreeObserver observer = list.getViewTreeObserver();
        if (observer.isAlive()) { observer.removeOnPreDrawListener(revealFooter); }
    }
    private void observeAdapter() {
        RecyclerView.Adapter<?> adapter = list.getAdapter();
        if (adapter == observedAdapter) { return; }
        stopObservingAdapter();
        observedAdapter = adapter;
        if (observedAdapter != null) { observedAdapter.registerAdapterDataObserver(adapterObserver); }
    }
    private void stopObservingAdapter() {
        if (observedAdapter != null) {
            observedAdapter.unregisterAdapterDataObserver(adapterObserver);
            observedAdapter = null;
        }
    }
    private void invalidateFooterInsets() {
        if (reservedHeight == 0) { return; }
        // 插入新消息不会自动使原末行的装饰缓存失效，需把提醒占位转移到新的末行。
        if (list.isComputingLayout()) {
            refreshInsetsAfterLayout = true;
        } else {
            list.invalidateItemDecorations();
        }
    }
    @Override public void getItemOffsets(Rect out, View view, RecyclerView parent, RecyclerView.State state) {
        out.bottom = 0;
        // adapterPosition 属于当前数据；预布局的 state.itemCount 仍是旧数量，不能混用。
        int position = parent.getChildAdapterPosition(view);
        if (parent.getAdapter() != null && position >= 0
                && position == parent.getAdapter().getItemCount() - 1) {
            out.bottom = reservedHeight;
        }
    }
    private String action(PLVChatBehaviorReminder.Item item) {
        switch (item.kind) {
            case VISIT: return list.getResources().getString(R.string.plv_chat_behavior_visit);
            case LIKE: return list.getResources().getString(R.string.plv_chat_behavior_like) + (item.count > 1 ? "×" + item.count : "");
            case FOLLOW: return list.getResources().getString(R.string.plv_chat_behavior_follow);
            default: return list.getResources().getString(R.string.plv_chat_behavior_reconnect);
        }
    }
    @Override public void onDrawOver(Canvas canvas, RecyclerView parent, RecyclerView.State state) {
        PLVChatBehaviorReminder.Item item = reminder.getCurrent();
        if (reservedHeight == 0 || item == null || !reminder.isHistoryReady() || parent.canScrollVertically(1)) { return; }
        configurePaint();
        float left = dp(portrait() ? 16 : 0), padX = dp(ecommerce ? 8 : 12), padY = dp(portrait() ? 8 : 4);
        float width = parent.getWidth() - left - dp(portrait() ? 16 : 0);
        if (width <= 2 * padX) { return; }
        float top = parent.getPaddingTop();
        if (state.getItemCount() > 0) {
            RecyclerView.ViewHolder holder = parent.findViewHolderForAdapterPosition(state.getItemCount() - 1);
            if (holder == null) { return; }
            View child = holder.itemView;
            top = child.getBottom() + ((RecyclerView.LayoutParams) child.getLayoutParams()).bottomMargin + dp(3);
        } else if (ecommerce || style.isLandscape()) {
            top = parent.getHeight() - reservedHeight;
        }
        PLVViewerNameMaskMapper mapper = PLVChannelFeatureManager.onChannel(room.getConfig().getChannelId())
                .getOrDefault(PLVChannelFeature.LIVE_VIEWER_NAME_MASK_TYPE, PLVViewerNameMaskMapper.KEEP_SOURCE);
        String nick = mapper.invoke(item.nick, "viewer", room.getConfig().getUser().getViewerId().equals(item.userId));
        String action = TextUtils.ellipsize(action(item), textPaint, width - 2 * padX, TextUtils.TruncateAt.END).toString();
        float actionWidth = textPaint.measureText(action), gap = nick.isEmpty() ? 0 : dp(4);
        float nickWidth = Math.min(dp(82), Math.max(0, width - 2 * padX - actionWidth - gap));
        nick = TextUtils.ellipsize(nick, textPaint, nickWidth, TextUtils.TruncateAt.END).toString();
        nickWidth = textPaint.measureText(nick);
        if (badgeItem != item) {
            badgeItem = item;
            badgeLabels = PLVUserBadgeRenderer.levels(parent, item.userLevels, true);
        }
        SpannableStringBuilder label = badgeLabels;
        // 标签优先在昵称前，最多使用三分之一宽度，给昵称和行为文字留空间。
        CharSequence tags = TextUtils.ellipsize(label, textPaint, Math.max(0, (width - 2 * padX) * .35f), TextUtils.TruncateAt.END);
        SpannableStringBuilder line = new SpannableStringBuilder(tags).append(nick).append(" ").append(action);
        line.setSpan(new ForegroundColorSpan(0x99FFFFFF), tags.length(), tags.length() + nick.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        textPaint.setColor(Color.WHITE);
        CharSequence fitted = TextUtils.ellipsize(line, textPaint, width - 2 * padX, TextUtils.TruncateAt.END);
        StaticLayout layout = new StaticLayout(fitted, textPaint, Math.max(1, (int) (width - 2 * padX)), Layout.Alignment.ALIGN_NORMAL, 1, 0, false);
        float height = Math.max(textPaint.getFontSpacing(), layout.getHeight()) + 2 * padY;
        float lineWidth = Math.min(width - 2 * padX, Layout.getDesiredWidth(fitted, textPaint));
        canvas.drawRoundRect(new RectF(left, top, left + 2 * padX + lineWidth, top + height), dp(12), dp(12), background);
        canvas.save(); canvas.translate(left + padX, top + padY); layout.draw(canvas); canvas.restore();
    }
}
