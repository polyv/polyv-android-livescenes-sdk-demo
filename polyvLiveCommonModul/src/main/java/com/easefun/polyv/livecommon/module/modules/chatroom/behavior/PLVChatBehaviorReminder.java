package com.easefun.polyv.livecommon.module.modules.chatroom.behavior;

import com.plv.socket.user.PLVUserLevel;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 聊天末尾行为提醒，不进入消息列表或历史；由主线程调用。 */
public class PLVChatBehaviorReminder {
    public interface Clock { long now(); }
    public enum Kind { VISIT, LIKE, FOLLOW, RECONNECT }
    public static final class Item {
        public final Kind kind;
        public final String userId, nick;
        public final long count;
        public final List<PLVUserLevel> userLevels;
        private Item(Kind kind, String userId, String nick, long count) {
            this(kind, userId, nick, count, Collections.emptyList());
        }
        private Item(Kind kind, String userId, String nick, long count, List<PLVUserLevel> levels) {
            this.kind = kind; this.userId = userId; this.nick = nick; this.count = count;
            this.userLevels = PLVUserLevel.snapshot(levels);
        }
    }
    private static final long MAX_COUNT = 9007199254740991L;
    private static final class LikeWindow {
        String userId, nick;
        long count, deadline, sequence;
        List<PLVUserLevel> levels;
    }
    private final Clock clock;
    private final Map<String, LikeWindow> likes = new HashMap<>();
    private final Set<Object> owners = new HashSet<>();
    private boolean enabled, closed, connected, hadDisconnect, destroyed, historyReady;
    private String selfUserId = "";
    private Item current, pending;
    private long shownAt, occupiedUntil, sequence;

    public PLVChatBehaviorReminder() { this(() -> System.nanoTime() / 1000000); }
    public PLVChatBehaviorReminder(Clock clock) { this.clock = clock; }
    public Item getCurrent() { return current; }
    public boolean isHistoryReady() { return historyReady; }
    public void setHistoryReady() { historyReady = true; }
    public void configure(boolean enabled, String selfUserId) {
        this.selfUserId = selfUserId;
        if (this.enabled == enabled) { return; }
        this.enabled = enabled;
        if (!enabled) {
            likes.clear(); pending = null;
            if (current != null && current.kind != Kind.RECONNECT) { clear(); }
        }
    }
    public void setClosed(boolean closed) {
        this.closed = closed;
        if (closed) { clear(); }
    }
    public void setVisible(Object owner, boolean visible) {
        if (destroyed) { return; }
        if (visible) { owners.add(owner); } else { owners.remove(owner); }
        if (!isVisible()) { clear(); }
    }
    private boolean isVisible() { return !destroyed && !closed && !owners.isEmpty(); }
    private boolean accepts() { return enabled && connected && isVisible(); }
    private boolean audience(String id, String nick, String role) {
        return id != null && !id.isEmpty() && nick != null && !nick.isEmpty()
                && ("viewer".equals(role) || "student".equals(role) || "slice".equals(role) || "listener".equals(role));
    }
    public void receiveVisit(String id, String nick, String role) { receiveVisit(id, nick, role, Collections.emptyList()); }
    public void receiveVisit(String id, String nick, String role, List<PLVUserLevel> levels) {
        if (accepts() && audience(id, nick, role) && !id.equals(selfUserId)) {
            enqueue(new Item(Kind.VISIT, id, nick, 1, levels));
        }
    }
    public void receiveLike(String id, String nick, String role, double count) { receiveLike(id, nick, role, count, Collections.emptyList()); }
    public void receiveLike(String id, String nick, String role, double count, List<PLVUserLevel> levels) {
        if (!accepts() || !audience(id, nick, role) || Double.isNaN(count) || Double.isInfinite(count)
                || count <= 0 || count > MAX_COUNT || count != Math.floor(count)) { return; }
        LikeWindow window = likes.get(id);
        if (window != null && clock.now() >= window.deadline) {
            likes.remove(id);
            enqueue(new Item(Kind.LIKE, window.userId, window.nick, window.count, window.levels));
            window = null;
        }
        if (window == null) {
            window = new LikeWindow(); window.userId = id; window.nick = nick;
            window.deadline = clock.now() + 2000; window.sequence = sequence++;
            likes.put(id, window);
        }
        window.levels = PLVUserLevel.snapshot(levels);
        window.count = Math.min(MAX_COUNT, window.count + (long) count);
    }
    public void receiveFollow(String nick, double time) { receiveFollow(nick, time, Collections.emptyList()); }
    public void receiveFollow(String nick, double time, List<PLVUserLevel> levels) {
        if (accepts() && nick != null && !nick.trim().isEmpty() && !Double.isNaN(time) && !Double.isInfinite(time)) {
            enqueue(new Item(Kind.FOLLOW, "", nick, 1, levels));
        }
    }
    public void selfDidSendMessage() {
        if (current == null || current.kind == Kind.RECONNECT || clock.now() - shownAt < 5000) { return; }
        current = null;
        Item next = pending; pending = null;
        if (next != null) { show(next); }
    }
    public void socketDidDisconnect() { hadDisconnect = true; socketDidFail(); }
    public void socketDidFail() { connected = false; clear(); }
    public void socketDidLogin() {
        if (destroyed) { return; }
        connected = true;
        boolean reconnect = hadDisconnect; hadDisconnect = false;
        if (reconnect && isVisible()) { clear(); show(new Item(Kind.RECONNECT, "", "", 1)); }
    }
    public void tick() {
        if (!connected || !isVisible()) { return; }
        long now = clock.now();
        if (pending != null && now >= occupiedUntil) { Item next = pending; pending = null; show(next); }
        ArrayList<LikeWindow> windows = new ArrayList<>(likes.values());
        Collections.sort(windows, (a, b) -> {
            int order = Long.compare(a.deadline, b.deadline);
            return order != 0 ? order : Long.compare(a.sequence, b.sequence);
        });
        for (LikeWindow window : windows) {
            if (window.deadline > now) { break; }
            if (accepts() && likes.remove(window.userId) != null) {
                enqueue(new Item(Kind.LIKE, window.userId, window.nick, window.count, window.levels));
            }
        }
    }
    private void enqueue(Item item) {
        if (current != null && clock.now() < occupiedUntil) { pending = item; }
        else { pending = null; show(item); }
    }
    private void show(Item item) {
        current = item; shownAt = clock.now();
        occupiedUntil = shownAt + (item.kind == Kind.RECONNECT ? 2000 : 1000);
    }
    public void clear() { likes.clear(); pending = null; current = null; }
    public void destroy() { destroyed = true; connected = false; owners.clear(); clear(); }
}
