package com.easefun.polyv.livecommon.module.modules.commodity.hotbanner;

import com.plv.socket.event.commodity.PLVProductContentBean;
import java.util.*;

/** 主线程使用；热榜机会、播放队列和实时商品事件独立于商品推送卡片。 */
public class PLVProductHotBannerController {
    public static final int TOP = 0, EXPLAIN = 1, PUSH = 2;
    public interface Callback<T> { void accept(T value); }
    public interface Loader {
        void top(List<Integer> ids, Callback<TopResult> callback);
        void product(int id, Callback<PLVProductContentBean> callback);
    }
    public interface Scheduler { Runnable later(long millis, Runnable action); }
    public interface Store { boolean used(String key); void put(String key); void remove(String key); }
    public static class Heat {
        public final int id;
        public final double times;
        public Heat(int id, double times) { this.id = id; this.times = times; }
    }
    public static class TopResult {
        public final List<Heat> list = new ArrayList<>(), products = new ArrayList<>();
    }
    public static class State {
        public final PLVProductContentBean product;
        public final int source;
        public final double target, value;
        public final long displayId;
        State(PLVProductContentBean product, int source, double target, double value, long id) {
            this.product = product; this.source = source; this.target = target; this.value = value; displayId = id;
        }
    }
    private static class Item {
        int id, source, detailRevision;
        Double times;
        boolean requested, loaded;
        PLVProductContentBean product;
        List<Callback<PLVProductContentBean>> callbacks = new ArrayList<>();
        Item(int id, int source, Double times) { this.id = id; this.source = source; this.times = times; }
    }
    private static final Set<String> RESERVED = new HashSet<>();
    private final String prefix;
    private String session;
    private final Store store;
    private final Loader loader;
    private final Scheduler scheduler;
    private final Callback<State> listener;
    private final Set<String> reservations = new HashSet<>();
    private final List<Item> queue = new ArrayList<>();
    private final Map<Integer, Double> heat = new HashMap<>();
    private final Set<Integer> excluded = new HashSet<>(), unavailable = new HashSet<>();
    private final List<Runnable> cancellations = new ArrayList<>();
    private final boolean enabled;
    private boolean active = true, started, loadingTop, consumed, abandoned, disposed;
    private long revision, eventRevision, displayId;
    private Integer pendingId, explainingId;
    private int pendingSource;
    private State state;

    public PLVProductHotBannerController(String prefix, String session, boolean enabled, Store store,
                                        Loader loader, Scheduler scheduler, Callback<State> listener) {
        this.prefix = prefix; this.session = session; this.enabled = enabled; this.store = store;
        this.loader = loader; this.scheduler = scheduler; this.listener = listener;
    }
    public State getState() { return state; }
    private String key() { return prefix + (session == null || session.isEmpty() ? "pending" : session); }
    private void reserve(String key) { reservations.add(key); RESERVED.add(key); }
    private void release() { RESERVED.removeAll(reservations); reservations.clear(); }
    private void consume() {
        consumed = true; store.put(key());
        if (session != null && !session.isEmpty()) { store.remove(prefix + "pending"); }
        release();
    }
    private boolean claim() {
        if (store.used(key()) || store.used(prefix + "pending")) { consume(); return false; }
        if (RESERVED.contains(key()) || RESERVED.contains(prefix + "pending")) { return false; }
        reserve(key()); return true;
    }
    public void updateSession(String value) {
        if (disposed || value == null || value.isEmpty() || value.equals(session)) { return; }
        session = value;
        if (consumed) { consume(); } else if (!reservations.isEmpty()) { reserve(key()); }
    }
    private static boolean valid(double value) { return !Double.isNaN(value) && !Double.isInfinite(value) && value >= 1; }
    public void updateHeat(int id, double value) { if (!disposed && id > 0 && valid(value)) { heat.put(id, Math.floor(value)); } }
    private void cache(TopResult result) {
        if (result == null) { return; }
        List<Heat> all = new ArrayList<>(result.products); all.addAll(result.list);
        for (Heat record : all) { if (!heat.containsKey(record.id)) { updateHeat(record.id, record.times); } }
    }
    public void start(int explaining, int pushing) {
        if (started || disposed) { return; } started = true;
        if (!enabled) { return; }
        List<Integer> ids = new ArrayList<>();
        if (explaining > 0) { ids.add(explaining); }
        if (pushing > 0 && !ids.contains(pushing)) { ids.add(pushing); }
        final boolean claimed = claim();
        if (!claimed && ids.isEmpty()) { return; }
        if (abandoned) { if (claimed) { release(); } return; }
        final long event = eventRevision;
        if (claimed) { loadingTop = true; }
        loader.top(ids, result -> {
            if (claimed) {
                loadingTop = false;
                if (result != null && !result.list.isEmpty()) { consume(); }
                release();
            }
            if (disposed || abandoned) { return; }
            cache(result); queue.clear();
            if (eventRevision == event) {
                if (explaining > 0) { queue.add(new Item(explaining, EXPLAIN, null)); }
                if (pushing > 0) { queue.add(new Item(pushing, PUSH, null)); }
            }
            if (claimed && result != null) {
                for (Heat record : result.list) { if (record.id > 0) { queue.add(new Item(record.id, TOP, record.times)); } }
            }
            resume();
        });
    }
    private boolean canShow() { return enabled && active && !disposed; }
    private void publish(State value) { state = value; listener.accept(value); }
    private void clear() {
        revision++; pendingId = null;
        for (Runnable cancel : new ArrayList<>(cancellations)) { cancel.run(); }
        cancellations.clear(); publish(null);
    }
    private void later(long ms, Runnable action) { cancellations.add(scheduler.later(ms, action)); }
    private void load(Item item, Callback<PLVProductContentBean> callback) {
        if (item.loaded) { callback.accept(item.product); return; }
        item.callbacks.add(callback);
        if (item.requested) { return; } item.requested = true;
        int detailRevision = item.detailRevision;
        List<Callback<PLVProductContentBean>> waiting = item.callbacks;
        loader.product(item.id, product -> {
            boolean valid = detailRevision == item.detailRevision;
            if (valid) { item.product = product; item.loaded = true; }
            List<Callback<PLVProductContentBean>> callbacks = new ArrayList<>(waiting); waiting.clear();
            for (Callback<PLVProductContentBean> cb : callbacks) { cb.accept(valid ? product : null); }
        });
    }
    private void prefetch() {
        if (state == null || !canShow() || abandoned) { return; }
        for (Item item : queue) {
            if (item.id == state.product.getProductId() && item == queue.get(0) || excluded.contains(item.id) || unavailable.contains(item.id)) { continue; }
            load(item, product -> { }); break;
        }
    }
    private void show(int id, int source, Item item, Callback<Integer> completion) {
        clear();
        if (!canShow() || unavailable.contains(id)) { completion.accept(0); return; }
        Double target = item != null && item.times != null ? item.times : heat.get(id);
        boolean hasHeat = target != null && valid(target);
        if (!hasHeat && item != null) { completion.accept(0); return; }
        long token = revision; pendingId = id; pendingSource = source;
        Callback<PLVProductContentBean> loaded = product -> {
            if (disposed || token != revision) { completion.accept(2); return; }
            pendingId = null;
            if (!canShow() || unavailable.contains(id) || product == null || product.getStatus() != 1) { completion.accept(0); return; }
            Double latest = item != null && item.times != null ? item.times : heat.get(id);
            if (latest == null || !valid(latest)) { completion.accept(0); return; }
            double total = Math.floor(latest); long display = ++displayId;
            if (source != TOP) { excluded.add(id); }
            publish(new State(product, source, total, stage(total, .02), display)); prefetch();
            long[] delays = {1500, 3000, 4000}; double[] ratios = {.15, .65, 1};
            for (int i = 0; i < delays.length; i++) {
                final double ratio = ratios[i];
                later(delays[i], () -> {
                    if (revision == token && state != null && state.value != stage(total, ratio)) {
                        publish(new State(product, source, total, stage(total, ratio), display));
                    }
                });
            }
            later(5000, () -> {
                if (revision != token) { return; } clear();
                if (item != null) {
                    if (!queue.isEmpty() && queue.get(0) == item) { queue.remove(0); }
                    if (source == TOP) { later(1000, this::resume); } else { resume(); }
                } else if (source == PUSH) { resume(); }
            });
            completion.accept(1);
        };
        if (item != null) { load(item, loaded); }
        else if (hasHeat) { loader.product(id, loaded); }
        else {
            loader.top(Collections.singletonList(id), result -> {
                if (disposed || token != revision) { completion.accept(2); return; }
                cache(result);
                if (!heat.containsKey(id) || !canShow() || unavailable.contains(id)) { pendingId = null; completion.accept(0); return; }
                loader.product(id, loaded);
            });
        }
    }
    private static double stage(double target, double ratio) { return Math.max(1, Math.min(target, Math.floor(target * ratio))); }
    private void resume() {
        if (!canShow() || explainingId != null || state != null || pendingId != null || abandoned || queue.isEmpty()) { return; }
        Item item = queue.get(0);
        if (excluded.contains(item.id) || unavailable.contains(item.id)) { queue.remove(0); resume(); return; }
        show(item.id, item.source, item, result -> {
            if (result != 0 || state != null || pendingId != null || explainingId != null || !canShow() || abandoned || queue.isEmpty() || queue.get(0) != item) { return; }
            queue.remove(0); resume();
        });
    }
    private void removeSnapshots(int source, Integer id) {
        Iterator<Item> it = queue.iterator();
        while (it.hasNext()) { Item item = it.next(); if (item.source != TOP && (source < 0 || item.source == source) && (id == null || item.id == id)) { it.remove(); } }
    }
    private boolean isDisplayingOrLoading(int id) {
        return state != null && state.product.getProductId() == id || Objects.equals(pendingId, id);
    }
    public void explain(int id) {
        if (disposed || id <= 0) { return; } eventRevision++;
        if (unavailable.contains(id) || Objects.equals(explainingId, id)) { return; }
        removeSnapshots(-1, null); explainingId = id;
        // 讲解状态仍生效，但相同商品不重启计时，也不因重复消息重发请求。
        if (isDisplayingOrLoading(id)) { return; }
        show(id, EXPLAIN, null, result -> { });
    }
    public void stopExplain(int id) {
        if (disposed) { return; } eventRevision++; removeSnapshots(EXPLAIN, id);
        boolean showing = state != null && state.source == EXPLAIN && state.product.getProductId() == id;
        boolean loading = Objects.equals(pendingId, id) && pendingSource == EXPLAIN;
        if (Objects.equals(explainingId, id)) { explainingId = null; clear(); resume(); }
        else if (explainingId == null && (showing || loading)) { clear(); resume(); }
    }
    public void push(int id) {
        if (disposed || id <= 0) { return; } eventRevision++;
        if (explainingId != null || state != null && state.source == EXPLAIN || pendingId != null && pendingSource == EXPLAIN || !canShow()) { return; }
        if (isDisplayingOrLoading(id)) { return; }
        removeSnapshots(-1, null); show(id, PUSH, null, result -> { if (result == 0) { resume(); } });
    }
    public void cancelPush(Integer id) {
        if (disposed) { return; } eventRevision++; removeSnapshots(PUSH, id);
        boolean showing = state != null && state.source == PUSH && (id == null || state.product.getProductId() == id);
        boolean loading = pendingId != null && pendingSource == PUSH && (id == null || pendingId.equals(id));
        if (showing || loading) { clear(); resume(); }
    }
    public void removeProduct(int id) {
        if (disposed || id <= 0) { return; } eventRevision++; unavailable.add(id);
        for (Item item : queue) { if (item.id == id) { item.detailRevision++; item.loaded = false; item.requested = false; item.product = null; item.callbacks = new ArrayList<>(); } }
        if (Objects.equals(explainingId, id)) { explainingId = null; }
        if (Objects.equals(pendingId, id) || state != null && state.product.getProductId() == id) { clear(); }
        resume(); prefetch();
    }
    public void makeAvailable(int id) { unavailable.remove(id); }
    public void refresh() {
        State current = state;
        if (current == null || disposed) { return; }
        loader.product(current.product.getProductId(), latest -> {
            if (disposed || state == null || state.displayId != current.displayId) { return; }
            if (latest == null || latest.getStatus() != 1) { removeProduct(current.product.getProductId()); }
        });
    }
    public void setActive(boolean value) {
        if (active == value || disposed) { return; } active = value;
        if (!active) { abandoned = true; queue.clear(); clear(); }
    }
    public void destroy() { if (disposed) { return; } disposed = true; abandoned = true; queue.clear(); clear(); if (!loadingTop) { release(); } }
}
