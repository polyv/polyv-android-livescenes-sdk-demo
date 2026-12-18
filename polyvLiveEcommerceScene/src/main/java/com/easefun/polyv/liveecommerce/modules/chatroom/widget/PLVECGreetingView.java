package com.easefun.polyv.liveecommerce.modules.chatroom.widget;

import android.content.Context;
import android.support.annotation.NonNull;
import android.support.annotation.Nullable;
import android.text.SpannableStringBuilder;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.TranslateAnimation;
import android.widget.FrameLayout;
import android.widget.TextView;

import com.easefun.polyv.livecommon.module.modules.chatroom.badge.PLVUserBadgeRenderer;
import com.easefun.polyv.livecommon.module.utils.PLVStringTruncator;
import com.easefun.polyv.liveecommerce.R;
import com.plv.foundationsdk.log.PLVCommonLog;
import com.plv.livescenes.access.PLVChannelFeature;
import com.plv.livescenes.access.PLVChannelFeatureManager;
import com.plv.livescenes.chatroom.PLVViewerNameMaskMapper;
import com.plv.livescenes.model.PLVLiveClassDetailVO;
import com.plv.socket.event.login.PLVLoginEvent;
import com.plv.socket.impl.PLVSocketManager;
import com.plv.socket.user.PLVUserLevel;

import io.reactivex.Observable;
import io.reactivex.android.schedulers.AndroidSchedulers;
import io.reactivex.disposables.Disposable;
import io.reactivex.functions.Consumer;
import io.reactivex.schedulers.Schedulers;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;

public class PLVECGreetingView extends FrameLayout {
    private static final String TAG = "PLVECGreetingView";
    private static final int LOGIN_EVENT_MAX_LENGTH = 100;
    private TextView greetTv;
    private List<PLVLoginEvent> loginEventList = new ArrayList<>();
    private boolean isStart;
    private Disposable acceptLoginDisposable;
    private PLVLiveClassDetailVO classDetailVO;

    public PLVECGreetingView(@NonNull Context context) {
        this(context, null);
    }

    public PLVECGreetingView(@NonNull Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public PLVECGreetingView(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        initView();
    }

    private void initView() {
        View.inflate(getContext(), R.layout.plvec_chat_greeting_layout, this);
        greetTv = findViewById(R.id.greet_tv);
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        loginEventList.clear();
        if (acceptLoginDisposable != null) {
            acceptLoginDisposable.dispose();
        }
    }

    private void showGreetingText() {
        if (loginEventList.isEmpty()) {
            setVisibility(View.INVISIBLE);
            TranslateAnimation animation = new TranslateAnimation(0f, -getWidth(), 0f, 0f);
            animation.setDuration(500);
            startAnimation(animation);
            isStart = !isStart;
            return;
        }

        SpannableStringBuilder span;
        List<PLVUserLevel> levels = Collections.emptyList();
        if (loginEventList.size() >= 10) {
            StringBuilder stringBuilder = new StringBuilder();
            int lf = 0;
            int ls = 0;
            for (int i = 0; i <= 2; i++) {
                PLVLoginEvent loginEvent = loginEventList.get(i);
                String viewerName = maskViewerName(loginEvent);
                if (i != 2) {
                    stringBuilder.append(viewerName).append("、");
                } else {
                    stringBuilder.append(viewerName);
                }
                if (i == 0) {
                    lf = stringBuilder.toString().length() - 1;
                } else if (i == 1) {
                    ls = stringBuilder.toString().length() - lf - 2;
                }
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
            String viewerName = maskViewerName(loginEvent);
            viewerName = PLVStringTruncator.truncateToMax6ChineseWidth(viewerName);
            String fullText = "欢迎" + viewerName + "加入";
            if (classDetailVO != null && classDetailVO.getData() != null && classDetailVO.getData().visitEffectEnabled()) {
                fullText = classDetailVO.getData().getJoinVisitEffectTip(viewerName);
            }
            span = PLVUserBadgeRenderer.levels(greetTv, loginEvent.getUser().getUserLevels(), true).append(fullText);

            /**
             * ///暂时保留该代码
             * span.setSpan(new ForegroundColorSpan(Color.rgb(129, 147, 199)), 3, span.length() - 3, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
             */
         }
        final SpannableStringBuilder finalSpan = span;
        final List<PLVUserLevel> finalLevels = levels;

        acceptLoginDisposable = Observable.just(1)
                .observeOn(AndroidSchedulers.mainThread())
                .doOnNext(new Consumer<Integer>() {
                    @Override
                    public void accept(Integer integer) throws Exception {
                        setVisibility(View.VISIBLE);
                        PLVUserBadgeRenderer.applyEffectBackground(greetTv, finalLevels);
                        greetTv.setText(finalSpan);
                        TranslateAnimation animation = new TranslateAnimation(-getWidth(), 0f, 0f, 0f);
                        animation.setDuration(500);
                        startAnimation(animation);
                    }
                })
                .delay(500 + 2 * 1000, TimeUnit.MILLISECONDS, Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(new Consumer<Object>() {
                    @Override
                    public void accept(Object o) throws Exception {
                        showGreetingText();
                    }
                }, new Consumer<Throwable>() {
                    @Override
                    public void accept(Throwable throwable) throws Exception {
                        PLVCommonLog.e(TAG, "accept throwable:" + throwable.toString());
                    }
                });
    }

    public void setClassDetailVO(PLVLiveClassDetailVO classDetailVO) {
        this.classDetailVO = classDetailVO;
    }

    public void acceptGreetingMessage(final PLVLoginEvent loginEvent) {
        post(new Runnable() {
            @Override
            public void run() {
                if (loginEventList.size() >= LOGIN_EVENT_MAX_LENGTH) {
                    return;
                }
                loginEventList.add(loginEvent);
                if (!isStart) {
                    isStart = !isStart;
                    showGreetingText();
                }
            }
        });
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
