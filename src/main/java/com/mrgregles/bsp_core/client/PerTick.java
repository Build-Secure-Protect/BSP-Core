package com.mrgregles.bsp_core.client;

import net.minecraft.world.level.Level;

import java.util.WeakHashMap;
import java.util.function.Function;

/**
 * A renderer's look-ups of the world round a block (which neighbours join it, where its screen starts), worked out once a game
 * tick instead of once a frame: at a few hundred frames a second a renderer would otherwise ask the world for the same blocks
 * dozens of times between two changes. What a block shows can lag a change by at most one tick (1/20 s). Render thread only.
 */
public final class PerTick<K, V> {
    private static final class Entry<V> {
        long tick = Long.MIN_VALUE;
        V value;
    }

    private final WeakHashMap<K, Entry<V>> entries = new WeakHashMap<>();

    /** The value for {@code key}, from {@code compute} at most once a game tick of {@code level}. Pass a method reference that captures nothing. */
    public V get(K key, Level level, Function<K, V> compute) {
        Entry<V> e = entries.get(key);
        if (e == null) {
            e = new Entry<>();
            entries.put(key, e);
        }
        long now = level.getGameTime();
        if (e.tick != now) {
            e.value = compute.apply(key);
            e.tick = now;
        }
        return e.value;
    }
}
