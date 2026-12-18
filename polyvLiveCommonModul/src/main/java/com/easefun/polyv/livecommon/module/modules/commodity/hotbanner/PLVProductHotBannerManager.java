package com.easefun.polyv.livecommon.module.modules.commodity.hotbanner;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import com.easefun.polyv.livecommon.module.data.IPLVLiveRoomDataManager;
import com.easefun.polyv.livecommon.module.modules.socket.PLVSocketMessage;
import com.plv.foundationsdk.rx.PLVRxBus;
import com.plv.foundationsdk.utils.PLVGsonUtil;
import com.easefun.polyv.livescenes.config.PolyvLiveSDKClient;
import com.plv.livescenes.model.PLVLiveClassDetailVO;
import com.plv.livescenes.net.PLVApiManager;
import com.plv.livescenes.socket.PLVSocketWrapper;
import com.plv.foundationsdk.utils.PLVUtils;
import com.plv.foundationsdk.sign.PLVSignCreator;
import com.plv.socket.event.commodity.PLVProductContentBean;
import io.reactivex.android.schedulers.AndroidSchedulers;
import io.reactivex.schedulers.Schedulers;
import io.reactivex.disposables.CompositeDisposable;
import io.socket.client.Ack;
import org.json.*;
import java.util.*;

/** 负责横幅的 SDK 数据接入；展示时间和队列由 controller 管理。 */
public class PLVProductHotBannerManager implements PLVProductHotBannerController.Loader {
    private final IPLVLiveRoomDataManager room;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final CompositeDisposable subscriptions = new CompositeDisposable();
    private final SharedPreferences preferences;
    private final PLVProductHotBannerController.Callback<PLVProductHotBannerController.State> listener;
    private final Set<Integer> soldOut = new HashSet<>();
    private PLVProductHotBannerController controller;
    private boolean disposed;

    public PLVProductHotBannerManager(Context context, IPLVLiveRoomDataManager room,
            PLVProductHotBannerController.Callback<PLVProductHotBannerController.State> listener) {
        this.room = room; this.listener = listener;
        preferences = context.getApplicationContext().getSharedPreferences("plv_product_hot_banner", Context.MODE_PRIVATE);
        subscriptions.add(PLVRxBus.get().toObservable(PLVSocketMessage.class)
                .observeOn(AndroidSchedulers.mainThread()).subscribe(this::onSocket, error -> { }));
    }
    public PLVLiveClassDetailVO.DataBean detail() {
        if (room.getClassDetailVO().getValue() == null || room.getClassDetailVO().getValue().getData() == null) { return null; }
        return room.getClassDetailVO().getValue().getData().getData();
    }
    private String getBannerSessionId() {
        String session = room.getSessionId();
        // 播放器场次可能晚于聊天室就绪；先用频道详情中的场次，避免把已播场次当成 pending 再领热榜。
        if (TextUtils.isEmpty(session)) {
            PLVLiveClassDetailVO.DataBean detail = detail();
            session = detail == null ? null : detail.getSessionId();
        }
        return session == null ? "" : session;
    }
    public void setVisible(boolean visible) {
        if (disposed) { return; }
        boolean active = visible && PLVSocketWrapper.getInstance().isOnlineStatus();
        if (controller == null) {
            PLVLiveClassDetailVO.DataBean detail = detail();
            if (!active || detail == null) { return; }
            String channel = room.getConfig().getChannelId(), viewer = room.getConfig().getUser().getViewerId();
            if (TextUtils.isEmpty(channel) || TextUtils.isEmpty(viewer)) { return; }
            String prefix = "polyv:product-hot-banner:v1:" + Uri.encode(channel) + ":" + Uri.encode(viewer) + ":";
            controller = new PLVProductHotBannerController(prefix, Uri.encode(getBannerSessionId()),
                    detail.getEffect() != null && detail.getEffect().isProductHotBannerEnabled(),
                    new PLVProductHotBannerController.Store() {
                        public boolean used(String key) { return preferences.getBoolean(key, false); }
                        public void put(String key) { preferences.edit().putBoolean(key, true).apply(); }
                        public void remove(String key) { preferences.edit().remove(key).apply(); }
                    }, this, (ms, action) -> {
                        handler.postDelayed(action, ms); return () -> handler.removeCallbacks(action);
                    }, listener);
            int pushing = detail.getChannelProductPushingStatusVO() == null ? 0 : detail.getChannelProductPushingStatusVO().getProductId();
            controller.start(detail.getProductExplainingProductId(), pushing);
        } else {
            controller.updateSession(Uri.encode(getBannerSessionId())); controller.setActive(active);
        }
    }
    private void onSocket(PLVSocketMessage socket) {
        if (disposed || controller == null) { return; }
        String event = socket.getEvent();
        if (!"PRODUCT_MESSAGE".equals(event) && !"PRODUCT_CLICK_TIMES".equals(event) && !"REFRESH_PRODUCT_LIST".equals(event)) { return; }
        try {
            JSONObject data = new JSONObject(socket.getMessage());
            if (data.optBoolean("plvLocalProductSnapshot")) { return; }
            if ("PRODUCT_CLICK_TIMES".equals(event)) {
                if ("product".equals(socket.getListenEvent()) && data.opt("times") instanceof Number) {
                    controller.updateHeat(data.optInt("productId"), ((Number) data.get("times")).doubleValue());
                }
            } else if ("REFRESH_PRODUCT_LIST".equals(event)) { controller.refresh(); }
            else if ("message".equals(socket.getListenEvent())) {
                JSONObject content = data.optJSONObject("content");
                int id = content == null ? 0 : content.optInt("productId");
                switch (data.optInt("status")) {
                    case 9: controller.push(id); break;
                    case 11: controller.cancelPush(id > 0 ? id : null); break;
                    case 5:
                        if (content == null || content.optInt("status") != 1) { controller.removeProduct(id); }
                        else if ("explaining".equals(content.optString("explainStatus"))) { controller.explain(id); }
                        else { controller.stopExplain(id); }
                        break;
                    case 1: controller.makeAvailable(id); break;
                    case 2: case 3: controller.removeProduct(id); break;
                    default: break;
                }
            }
        } catch (JSONException ignored) { }
    }
    @Override public void top(List<Integer> ids, PLVProductHotBannerController.Callback<PLVProductHotBannerController.TopResult> callback) {
        final boolean[] finished = {false};
        PLVProductHotBannerController.Callback<PLVProductHotBannerController.TopResult> finish = result -> {
            if (finished[0]) { return; } finished[0] = true; callback.accept(result);
        };
        final Runnable timeout = () -> finish.accept(null);
        handler.postDelayed(timeout, 10000);
        if (!PLVSocketWrapper.getInstance().isOnlineStatus()) { handler.removeCallbacks(timeout); finish.accept(null); return; }
        try {
            JSONObject request = new JSONObject().put("EVENT", "GET_PRODUCT_CLICK_TOP")
                    .put("roomId", room.getConfig().getChannelId())
                    .put("data", new JSONObject().put("limit", 5).put("productIds", new JSONArray(ids)));
            PLVSocketWrapper.getInstance().emit("product", new Object[]{request.toString()}, new Ack() {
                @Override public void call(Object... args) {
                    handler.post(() -> {
                        handler.removeCallbacks(timeout);
                        try {
                            Object value = args.length > 0 ? args[0] : null;
                            if (value instanceof String) { value = new JSONObject((String) value); }
                            if (!(value instanceof JSONObject)) { finish.accept(null); return; }
                            JSONObject payload = (JSONObject) value;
                            if (!(payload.opt("list") instanceof JSONArray)) {
                                Object nested = payload.opt("data");
                                if (nested instanceof String) { nested = new JSONObject((String) nested); }
                                if (nested instanceof JSONObject) { payload = (JSONObject) nested; }
                            }
                            if (!(payload.opt("list") instanceof JSONArray)) { finish.accept(null); return; }
                            PLVProductHotBannerController.TopResult result = new PLVProductHotBannerController.TopResult();
                            readHeat(payload.optJSONArray("list"), result.list);
                            readHeat(payload.optJSONArray("productList"), result.products);
                            finish.accept(result);
                        } catch (JSONException e) { finish.accept(null); }
                    });
                }
            });
        } catch (JSONException e) { handler.removeCallbacks(timeout); finish.accept(null); }
    }
    private void readHeat(JSONArray array, List<PLVProductHotBannerController.Heat> target) {
        if (array == null) { return; }
        for (int i = 0; i < array.length(); i++) {
            JSONObject row = array.optJSONObject(i);
            if (row != null) { target.add(new PLVProductHotBannerController.Heat(row.optInt("productId"), row.opt("times") instanceof Number ? ((Number) row.opt("times")).doubleValue() : Double.NaN)); }
        }
    }
    @Override public void product(int id, PLVProductHotBannerController.Callback<PLVProductContentBean> callback) {
        String channel = room.getConfig().getChannelId(), appId = PolyvLiveSDKClient.getInstance().getAppId();
        long now = System.currentTimeMillis(); Map<String, String> params = new HashMap<>();
        params.put("appId", appId); params.put("timestamp", String.valueOf(now)); params.put("channelId", channel); params.put("productId", String.valueOf(id));
        String[] sign = PLVSignCreator.createSignWithSignatureNonce(PolyvLiveSDKClient.getInstance().getAppSecret(), params);
        subscriptions.add(PLVApiManager.getPlvLiveStatusApi().getProductById(id, now, channel, appId, sign[0], PLVSignCreator.getSignatureMethod(), sign[1])
                .subscribeOn(Schedulers.io()).map(body -> {
                    String data = new JSONObject(body.string()).optString("data");
                    return PLVUtils.parseProductEncryptData(data);
                }).observeOn(AndroidSchedulers.mainThread()).subscribe(json -> {
                    PLVProductContentBean product = PLVGsonUtil.fromJson(PLVProductContentBean.class, json);
                    JSONObject raw = new JSONObject(json);
                    if (raw.optBoolean("soldOut") || "Y".equalsIgnoreCase(raw.optString("markAsSoldout")) || "Y".equalsIgnoreCase(raw.optString("forceShowSoldOut"))) { soldOut.add(id); } else { soldOut.remove(id); }
                    callback.accept(product);
                }, error -> callback.accept(null)));
    }
    public void trackClick(PLVProductContentBean product) {
        com.easefun.polyv.livecommon.module.modules.log.PLVTrackLogHelper.trackClickProductHotBanner(room, product);
    }
    public boolean productClickEnabled() {
        PLVLiveClassDetailVO.DataBean detail = detail();
        if (detail == null) { return false; }
        if (detail.isProductHotEffectEnabled()) { return true; }
        com.google.gson.JsonElement promotion = detail.getPromotionInfo();
        if (promotion == null || !promotion.isJsonObject()) { return false; }
        com.google.gson.JsonElement flag = promotion.getAsJsonObject().get("productLinkJumpTipEnabled");
        return flag != null && flag.isJsonPrimitive() && "Y".equalsIgnoreCase(flag.getAsString());
    }
    public boolean canBuy(PLVProductContentBean product) {
        return !disposed && product != null && product.getStatus() == 1 && !soldOut.contains(product.getProductId())
                && (product.isOpenPrice() || product.isFinanceProduct() || product.isPositionProduct());
    }
    public void destroy() { if (disposed) { return; } disposed = true; if (controller != null) { controller.destroy(); } subscriptions.dispose(); }
}
