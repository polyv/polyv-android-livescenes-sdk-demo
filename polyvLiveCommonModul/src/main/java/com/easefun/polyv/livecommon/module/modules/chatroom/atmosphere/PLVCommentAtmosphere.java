package com.easefun.polyv.livecommon.module.modules.chatroom.atmosphere;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/** 评论氛围状态。仅在主线程访问；不接收历史消息，横竖屏共享同一个实例。 */
public class PLVCommentAtmosphere {
    public interface Clock { long now(); }
    public interface Display {
        void onChanged();
    }

    public static class Item {
        public final String content;
        public long count;
        final long enqueuedAt;
        Item(String content, long count, long now) {
            this.content = content;
            this.count = count;
            this.enqueuedAt = now;
        }
    }

    private static class Window {
        long count;
        int triggerCount;
        long deadline;
    }

    private final Clock clock;
    private final Map<String, Window> windows = new LinkedHashMap<>();
    private final LinkedHashSet<String> messageIds = new LinkedHashSet<>();
    private final List<Item> queue = new ArrayList<>();
    private final List<Display> displays = new ArrayList<>();
    private boolean enabled;
    private int threshold = 10;
    private Item current;
    private long startedAt;

    public PLVCommentAtmosphere() { this(() -> System.nanoTime() / 1000000); }
    public PLVCommentAtmosphere(Clock clock) { this.clock = clock; }

    public void configure(boolean enabled, int threshold) {
        if (this.enabled != enabled) {
            this.enabled = enabled;
            if (!enabled) { messageIds.clear(); clear(); }
        }
        int valid = threshold >= 2 && threshold <= 999 ? threshold : 10;
        if (this.threshold != valid) {
            this.threshold = valid;
            for (Window window : windows.values()) {
                window.triggerCount = 0;
                window.deadline = 0;
            }
        }
    }

    public void addDisplay(Display display) {
        if (!displays.contains(display)) { displays.add(display); }
    }
    public void removeDisplay(Display display) { displays.remove(display); }

    public static String normalizedContent(String content) {
        if (content == null) { return ""; }
        return content.replace("&nbsp;", " ")
                .replaceAll("[\\u0009-\\u000D\\u0020\\u00A0\\u1680\\u2000-\\u200A\\u2028\\u2029\\u202F\\u205F\\u3000\\uFEFF]+", " ").trim();
    }

    public void receive(String content, String messageId, String role, String actor) {
        if (!enabled) { return; }
        boolean audience = "student".equals(role) || "slice".equals(role)
                || "viewer".equals(role) || "listener".equals(role)
                || ("dummy".equals(role) && (actor == null || actor.isEmpty() || "观众".equals(actor)));
        String key = normalizedContent(content);
        if (!audience || key.isEmpty() || messageId == null || messageId.isEmpty()
                || !messageIds.add(messageId)) { return; }
        if (messageIds.size() > 5000) { messageIds.remove(messageIds.iterator().next()); }
        tick();
        Item item = find(key);
        Window window = windows.get(key);
        if (window == null) {
            window = new Window();
            window.count = item == null ? 0 : item.count;
            windows.put(key, window);
        }
        window.count++;
        window.triggerCount++;
        if (window.triggerCount == 1) { window.deadline = clock.now() + 30000; }
        if (item != null) { item.count = window.count; changed(); }
        if (window.triggerCount < threshold) { return; }
        window.triggerCount = 0;
        window.deadline = 0;
        if (item != null) { return; }
        item = new Item(key, window.count, clock.now());
        if (current == null) { current = item; startedAt = clock.now(); }
        else {
            if (queue.size() >= 3) { windows.remove(queue.remove(0).content); }
            queue.add(item);
        }
        changed();
    }

    private Item find(String content) {
        if (current != null && current.content.equals(content)) { return current; }
        for (Item item : queue) { if (item.content.equals(content)) { return item; } }
        return null;
    }

    public void tick() {
        if (!enabled) { return; }
        long now = clock.now();
        Iterator<Window> iterator = windows.values().iterator();
        while (iterator.hasNext()) {
            Window window = iterator.next();
            if (window.deadline > 0 && now >= window.deadline) { iterator.remove(); }
        }
        if (current != null && now - startedAt >= 10000) {
            windows.remove(current.content);
            current = null;
            while (!queue.isEmpty()) {
                Item next = queue.remove(0);
                if (now - next.enqueuedAt > 15000) { windows.remove(next.content); continue; }
                current = next;
                startedAt = now;
                break;
            }
            changed();
        }
    }

    public Item getCurrent() { return current; }
    public long getElapsed() { return clock.now() - startedAt; }
    public boolean canSend() { return enabled && current != null && getElapsed() < 9700; }
    public void clear() { windows.clear(); queue.clear(); current = null; changed(); }
    public void destroy() { clear(); displays.clear(); messageIds.clear(); enabled = false; }
    private void changed() { for (Display display : new ArrayList<>(displays)) { display.onChanged(); } }
}
