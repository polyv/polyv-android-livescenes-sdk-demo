package com.easefun.polyv.livecloudclass.modules.chatroom.widget;

import android.content.Context;
import android.os.Looper;
import android.text.SpannableStringBuilder;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewGroup;

import com.easefun.polyv.livecommon.module.modules.chatroom.badge.PLVUserBadgeRenderer;
import com.easefun.polyv.livecommon.module.utils.PLVStringTruncator;
import com.easefun.polyv.livecommon.ui.widget.PLVMarqueeTextView;
import com.easefun.polyv.livecloudclass.R;
import com.plv.livescenes.access.PLVChannelFeature;
import com.plv.livescenes.access.PLVChannelFeatureManager;
import com.plv.livescenes.chatroom.PLVViewerNameMaskMapper;
import com.plv.livescenes.model.PLVLiveClassDetailVO;
import com.plv.socket.event.login.PLVLoginEvent;
import com.plv.socket.impl.PLVSocketManager;
import com.plv.socket.user.PLVUserLevel;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

//need parent layout
public class PLVLCGreetingTextView extends PLVMarqueeTextView {
    private static final int LOGIN_EVENT_MAX_LENGTH = 100;
    private final List<PLVLoginEvent> loginEventList = new ArrayList<>();
    private boolean isStart;
    private final Runnable nextGreeting = new Runnable() {
        @Override
        public void run() {
            showGreetingText();
        }
    };
    private PLVLiveClassDetailVO classDetailVO;

    public PLVLCGreetingTextView(Context context) {
        super(context);
    }

    public PLVLCGreetingTextView(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    public PLVLCGreetingTextView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        loginEventList.clear();
        removeCallbacks(nextGreeting);
        isStart = false;
        setVisibility(View.INVISIBLE);
        if (getParent() instanceof ViewGroup) {
            ((ViewGroup) getParent()).setVisibility(View.GONE);
        }
    }

    private void showGreetingText() {
        if (loginEventList.isEmpty()) {
            stopScroll();
            setVisibility(View.INVISIBLE);
            ((ViewGroup) getParent()).setVisibility(View.GONE);
            ((ViewGroup) getParent()).clearAnimation();
            isStart = false;
            return;
        }

        SpannableStringBuilder span;
        List<PLVUserLevel> levels = Collections.emptyList();
        if (loginEventList.size() >= 10) {
            StringBuilder stringBuilder = new StringBuilder();
            for (int i = 0; i <= 2; i++) {
                PLVLoginEvent loginEvent = loginEventList.get(i);
                String viewerName = maskViewerName(loginEvent);
                if (i != 2)
                    stringBuilder.append(viewerName).append("、");
                else
                    stringBuilder.append(viewerName);
            }
            String text = PLVStringTruncator.truncateToMax6ChineseWidth(stringBuilder.toString());
            String nickName = String.format("%s 等%s人", text, loginEventList.size() + "");
            String fullText = "欢迎" + nickName + "加入";
            if (classDetailVO != null && classDetailVO.getData() != null && classDetailVO.getData().visitEffectEnabled()) {
                fullText = classDetailVO.getData().getJoinVisitEffectTip(nickName);
            }
            span = new SpannableStringBuilder(fullText);
            loginEventList.clear();
        } else {
            PLVLoginEvent loginEvent = loginEventList.remove(0);
            levels = loginEvent.getUser().getUserLevels();
            String viewerName = PLVStringTruncator.truncateToMax6ChineseWidth(maskViewerName(loginEvent));
            String fullText = "欢迎" + viewerName + "加入";
            if (classDetailVO != null && classDetailVO.getData() != null && classDetailVO.getData().visitEffectEnabled()) {
                fullText = classDetailVO.getData().getJoinVisitEffectTip(viewerName);
            }
            span = PLVUserBadgeRenderer.levels(this, loginEvent.getUser().getUserLevels(), true).append(fullText);
        }
        ViewGroup parent = (ViewGroup) getParent();
        parent.clearAnimation();
        parent.setVisibility(View.VISIBLE);
        setVisibility(View.INVISIBLE);
        PLVUserBadgeRenderer.applyEffectBackground(parent.findViewById(R.id.plvlc_greeting_background), levels);
        setText(span);
        setStopToCenter(true);
        setRndDuration(2000);
        setOnGetRollDurationListener(new OnGetRollDurationListener() {
            @Override
            public void onFirstGetRollDuration(int rollDuration) {
                // 从实际布局测量成功开始计时，包含延迟启动、完整滚动和末尾停留。
                removeCallbacks(nextGreeting);
                postDelayed(nextGreeting, getScrollFirstDelay() + (long) rollDuration + 2000);
            }
        });
        startScroll();
    }

    public void setClassDetailVO(PLVLiveClassDetailVO detailVO) {
        classDetailVO = detailVO;
    }

    public void acceptLoginEvent(final PLVLoginEvent loginEvent) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            post(new Runnable() {
                @Override
                public void run() {
                    acceptLoginEvent(loginEvent);
                }
            });
            return;
        }
        if (loginEvent == null || loginEvent.getUser() == null
                || loginEventList.size() >= LOGIN_EVENT_MAX_LENGTH) {
            return;
        }
        loginEventList.add(loginEvent);
        if (!isStart) {
            isStart = true;
            showGreetingText();
        }
    }

    private String maskViewerName(PLVLoginEvent loginEvent) {
        PLVViewerNameMaskMapper mapper = PLVChannelFeatureManager.onChannel(loginEvent.getUser().getChannelId())
                .getOrDefault(PLVChannelFeature.LIVE_VIEWER_NAME_MASK_TYPE, PLVViewerNameMaskMapper.KEEP_SOURCE);
        return mapper.invoke(
                loginEvent.getUser().getNick(),
                loginEvent.getUser().getUserType(),
                PLVSocketManager.getInstance().getLoginVO().getUserId().equals(loginEvent.getUser().getUserId())
        );
    }
}
