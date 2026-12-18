package com.easefun.polyv.streameralone.modules.streamer;

import android.graphics.Rect;
import android.support.annotation.Nullable;
import android.support.v7.widget.RecyclerView;
import android.view.View;
import android.view.ViewGroup;

import com.easefun.polyv.streameralone.modules.streamer.adapter.PLVSAStreamerAdapter;
import com.plv.livescenes.streamer.config.PLVStreamerConfig;
import com.plv.livescenes.streamer.mix.PLVStreamerMixLayoutV2;

import java.util.List;

/** 将讲师预览画布等比映射到预览区域，列表顺序同时决定悬浮窗层级。 */
final class PLVSAMixPreviewLayoutManager extends RecyclerView.LayoutManager {
    final Rect canvasBounds = new Rect();
    private final PLVSAStreamerAdapter adapter;
    private PLVStreamerMixLayoutV2 layout;
    private boolean collapsed;

    PLVSAMixPreviewLayoutManager(PLVSAStreamerAdapter adapter) {
        this.adapter = adapter;
    }

    static PLVStreamerMixLayoutV2 resolvePreviewLayout(PLVStreamerMixLayoutV2 source,
                                                       @Nullable PLVStreamerMixLayoutV2 previous,
                                                       boolean sharing, boolean landscape) {
        if (!sharing) {
            return source;
        }
        // 共享期间沿用讲师预览尺寸，只跟随布局选择和开播页转向，不跟随共享帧宽高。
        PLVStreamerMixLayoutV2 canvas = previous != null ? previous : source;
        if (canvas.width != canvas.height && (canvas.width > canvas.height) != landscape) {
            return new PLVStreamerMixLayoutV2(source.type, canvas.height, canvas.width);
        }
        return source.type == canvas.type ? canvas
                : new PLVStreamerMixLayoutV2(source.type, canvas.width, canvas.height);
    }

    void setMixLayout(PLVStreamerMixLayoutV2 source, boolean sharing, boolean landscape) {
        layout = resolvePreviewLayout(source, layout, sharing, landscape);
        if (!isRightList()) {
            collapsed = false;
        }
        requestLayout();
    }

    boolean isRightList() {
        return layout != null && layout.width > layout.height
                && layout.type == PLVStreamerConfig.MixLayoutType.SPEAKER_LIST_RIGHT;
    }

    void setCollapsed(boolean collapsed) {
        this.collapsed = collapsed;
        requestLayout();
    }

    @Override
    public RecyclerView.LayoutParams generateDefaultLayoutParams() {
        return new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
    }

    @Override
    public void onLayoutChildren(RecyclerView.Recycler recycler, RecyclerView.State state) {
        detachAndScrapAttachedViews(recycler);
        if (state.getItemCount() == 0 || getWidth() == 0 || getHeight() == 0) {
            return;
        }
        List<Integer> positions = adapter.getMixPositions();
        if (positions.isEmpty()) {
            return;
        }
        canvasBounds.set(0, 0, getWidth(), getHeight());
        if (layout == null) {
            place(recycler, positions.get(0), 0, 0, getWidth(), getHeight());
            return;
        }
        float scale = Math.min((float) getWidth() / layout.width, (float) getHeight() / layout.height);
        float x = (getWidth() - layout.width * scale) / 2;
        float y = (getHeight() - layout.height * scale) / 2;
        canvasBounds.set(Math.round(x), Math.round(y), Math.round(getWidth() - x), Math.round(getHeight() - y));
        List<PLVStreamerMixLayoutV2.Cell> cells = layout.calculate(collapsed ? 1 : positions.size());
        for (int i = 0; i < cells.size(); i++) {
            PLVStreamerMixLayoutV2.Cell cell = cells.get(i);
            place(recycler, positions.get(i), Math.round(x + cell.left * scale), Math.round(y + cell.top * scale),
                    Math.round(x + cell.right * scale), Math.round(y + cell.bottom * scale));
        }
    }

    private void place(RecyclerView.Recycler recycler, int position, int left, int top, int right, int bottom) {
        View child = recycler.getViewForPosition(position);
        addView(child);
        child.measure(View.MeasureSpec.makeMeasureSpec(right - left, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(bottom - top, View.MeasureSpec.EXACTLY));
        layoutDecorated(child, left, top, right, bottom);
    }
}
