package io.papermc.paper.network;

import io.netty.channel.Channel;
import net.kyori.adventure.key.Key;

import java.util.LinkedHashMap;
import java.util.Map;

/** What Paper tells plugins about new connections with, for the tests: it isn't in Paper's API, so plugins ask for it by name. */
public final class ChannelInitializeListenerHolder {

    private static final Map<Key, ChannelInitializeListener> ALL = new LinkedHashMap<>();

    private ChannelInitializeListenerHolder() {}

    public static void addListener(Key key, ChannelInitializeListener listener) {
        ALL.put(key, listener);
    }

    public static ChannelInitializeListener removeListener(Key key) {
        return ALL.remove(key);
    }

    /** Somebody connects. */
    public static void connect(Channel channel) {
        for (ChannelInitializeListener l : ALL.values()) l.afterInitChannel(channel);
    }

    public static int count() {
        return ALL.size();
    }
}

interface ChannelInitializeListener {
    void afterInitChannel(Channel channel);
}
