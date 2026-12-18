package com.easefun.polyv.liveecommerce.modules.chatroom;

import android.graphics.Color;
import android.support.annotation.Nullable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.view.View;
import android.widget.PopupWindow;

import com.easefun.polyv.livecommon.module.modules.chatroom.badge.PLVUserBadgeRenderer;
import com.easefun.polyv.livecommon.module.modules.chatroom.holder.PLVChatMessageBaseViewHolder;
import com.easefun.polyv.livecommon.ui.widget.itemview.PLVBaseViewData;
import com.easefun.polyv.livecommon.ui.widget.itemview.adapter.PLVBaseAdapter;
import com.easefun.polyv.liveecommerce.R;
import com.easefun.polyv.livescenes.socket.PolyvSocketWrapper;
import com.plv.foundationsdk.utils.PLVAppUtils;
import com.plv.livescenes.access.PLVChannelFeature;
import com.plv.livescenes.access.PLVChannelFeatureManager;
import com.plv.livescenes.chatroom.PLVViewerNameMaskMapper;
import com.plv.socket.impl.PLVSocketManager;

import java.lang.ref.WeakReference;

/**
 * 聊天室信息共同viewHolder
 */
public class PLVECChatMessageCommonViewHolder<Data extends PLVBaseViewData, Adapter extends PLVBaseAdapter> extends PLVChatMessageBaseViewHolder<Data, Adapter> {
    protected SpannableStringBuilder nickSpan;

    // 全局存储长按复制/回复的弹层
    @Nullable
    protected static WeakReference<PopupWindow> copyBoardPopupWindowRef;

    public PLVECChatMessageCommonViewHolder(View itemView, Adapter adapter) {
        super(itemView, adapter);
    }

    private void resetParams() {
        nickSpan = null;
    }

    @Override
    public void processData(Data data, int position) {
        super.processData(data, position);
        resetParams();
        generateNickSpan();
    }

    public static void hideCopyBoardPopupWindow() {
        if (copyBoardPopupWindowRef == null) {
            return;
        }
        PopupWindow popupWindow = copyBoardPopupWindowRef.get();
        if (popupWindow == null) {
            return;
        }
        if (popupWindow.isShowing()) {
            popupWindow.dismiss();
        }
        copyBoardPopupWindowRef = null;
    }

    private void generateNickSpan() {
        if (TextUtils.isEmpty(nickName)) {
            return;
        }
        nickSpan = new SpannableStringBuilder(maskViewerName(nickName));
        if (PolyvSocketWrapper.getInstance().getLoginVO().getUserId().equals(userId)) {
            nickSpan.append(PLVAppUtils.getString(R.string.plv_chat_me_2));
        }
        nickSpan.append(": ");
        nickSpan.setSpan(new ForegroundColorSpan(Color.parseColor("#FFD16B")), 0, nickSpan.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        nickSpan = PLVUserBadgeRenderer.prefix(itemView, userType, displayActor, displayAuthorization, userLevels, true).append(nickSpan);
    }

    private String maskViewerName(String nickName) {
        PLVViewerNameMaskMapper mapper = PLVChannelFeatureManager.onChannel(PLVSocketManager.getInstance().getLoginRoomId())
                .getOrDefault(PLVChannelFeature.LIVE_VIEWER_NAME_MASK_TYPE, PLVViewerNameMaskMapper.KEEP_SOURCE);
        return mapper.invoke(
                nickName,
                userType,
                PLVSocketManager.getInstance().getLoginVO().getUserId().equals(userId)
        );
    }
}
