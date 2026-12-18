package com.easefun.polyv.livecloudclass.modules.pagemenu.member.adapter;

import static com.plv.foundationsdk.utils.PLVFormatUtils.parseColor;

import android.graphics.Color;
import android.support.annotation.NonNull;
import android.support.annotation.Nullable;
import android.support.v7.widget.RecyclerView;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import com.easefun.polyv.livecloudclass.R;
import com.easefun.polyv.livecommon.module.modules.chatroom.badge.PLVUserBadgeRenderer;
import com.easefun.polyv.livecommon.module.utils.imageloader.PLVImageLoader;
import com.plv.livescenes.access.PLVChannelFeature;
import com.plv.livescenes.access.PLVChannelFeatureManager;
import com.plv.livescenes.chatroom.PLVViewerNameMaskMapper;
import com.plv.livescenes.model.PLVLiveViewerListVO;
import com.plv.thirdpart.blankj.utilcode.util.ScreenUtils;

import java.util.ArrayList;
import java.util.List;

import de.hdodenhof.circleimageview.CircleImageView;

/**
 * @author Hoshiiro
 */
public class PLVLCMemberListAdapter extends RecyclerView.Adapter<PLVLCMemberListAdapter.MemberListViewHolder> {

    private final List<PLVLiveViewerListVO.Data.LiveViewer> liveViewerList = new ArrayList<>();

    public static final int VIEW_TYPE_CONTENT = 0;
    public static final int VIEW_TYPE_FOOTER = 1;

    @NonNull
    @Override
    public MemberListViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        if (viewType == VIEW_TYPE_CONTENT) {
            return new MemberListViewHolder.Content(parent);
        } else {
            return new MemberListViewHolder.Footer(parent);
        }
    }

    @Override
    public void onBindViewHolder(@NonNull MemberListViewHolder holder, int position) {
        holder.bind(position < liveViewerList.size() ? liveViewerList.get(position) : null);
    }

    @Override
    public int getItemCount() {
        if (liveViewerList.size() > 20) {
            return liveViewerList.size() + 1/*footer*/;
        } else {
            return liveViewerList.size();
        }
    }

    @Override
    public int getItemViewType(int position) {
        if (position < liveViewerList.size()) {
            return VIEW_TYPE_CONTENT;
        } else {
            return VIEW_TYPE_FOOTER;
        }
    }

    public void updateList(List<PLVLiveViewerListVO.Data.LiveViewer> liveViewerList) {
        this.liveViewerList.clear();
        this.liveViewerList.addAll(liveViewerList);
        notifyDataSetChanged();
    }

    public static abstract class MemberListViewHolder extends RecyclerView.ViewHolder {

        public MemberListViewHolder(View itemView) {
            super(itemView);
        }

        public abstract void bind(@Nullable PLVLiveViewerListVO.Data.LiveViewer liveViewer);

        public static class Content extends MemberListViewHolder {

            private CircleImageView memberListAvatarIv;
            private TextView memberListNickTv;
            private TextView memberListActorTv;

            public Content(ViewGroup parent) {
                super(LayoutInflater.from(parent.getContext()).inflate(R.layout.plvlc_member_list_content_item, parent, false));
                memberListAvatarIv = itemView.findViewById(R.id.plvlc_member_list_avatar_iv);
                memberListNickTv = itemView.findViewById(R.id.plvlc_member_list_nick_tv);
                memberListActorTv = itemView.findViewById(R.id.plvlc_member_list_actor_tv);
            }


            public void bind(@Nullable PLVLiveViewerListVO.Data.LiveViewer liveViewer) {
                if (liveViewer == null) {
                    return;
                }
                final boolean isPortrait = ScreenUtils.isPortrait();
                PLVImageLoader.getInstance().loadImage(liveViewer.getAvatarUrl(), memberListAvatarIv);
                String nick = maskViewerName(liveViewer);
                if (Boolean.TRUE.equals(liveViewer.isMe())) {
                    memberListNickTv.setText(nick + itemView.getContext().getString(R.string.plv_chat_me_2));
                } else {
                    memberListNickTv.setText(nick);
                }
                memberListNickTv.requestLayout();
                if (isPortrait) {
                    memberListNickTv.setTextColor(Color.WHITE);
                } else {
                    memberListNickTv.setTextColor(parseColor("#CC000000"));
                }
                CharSequence tags = PLVUserBadgeRenderer.prefix(memberListActorTv, liveViewer.getUserType(), liveViewer.getDisplayActor(), liveViewer.getAuthorization(), liveViewer.getUserLevels(), isPortrait);
                memberListActorTv.setText(tags);
                memberListActorTv.setVisibility(tags.length() > 0 ? View.VISIBLE : View.GONE);
            }

            private String maskViewerName(PLVLiveViewerListVO.Data.LiveViewer liveViewer) {
                PLVViewerNameMaskMapper mapper = PLVChannelFeatureManager.onChannel(liveViewer.getChannelId())
                        .getOrDefault(PLVChannelFeature.LIVE_VIEWER_NAME_MASK_TYPE, PLVViewerNameMaskMapper.KEEP_SOURCE);
                return mapper.invoke(
                        liveViewer.getNick(),
                        liveViewer.getUserType(),
                        Boolean.TRUE.equals(liveViewer.isMe())
                );
            }

        }

        public static class Footer extends MemberListViewHolder {

            private TextView memberListFooterTv;

            public Footer(ViewGroup parent) {
                super(LayoutInflater.from(parent.getContext()).inflate(R.layout.plvlc_member_list_footer_item, parent, false));
                memberListFooterTv = itemView.findViewById(R.id.plvlc_member_list_footer_tv);
            }

            @Override
            public void bind(@Nullable PLVLiveViewerListVO.Data.LiveViewer liveViewer) {
                final boolean isPortrait = ScreenUtils.isPortrait();
                if (isPortrait) {
                    memberListFooterTv.setTextColor(parseColor("#66FFFFFF"));
                } else {
                    memberListFooterTv.setTextColor(parseColor("#66000000"));
                }
            }
        }

    }

}
