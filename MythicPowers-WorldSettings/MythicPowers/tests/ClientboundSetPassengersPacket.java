package net.minecraft.network.protocol.game;

import java.util.ArrayList;
import java.util.List;

/**
 * The server's message about who rides on whom, for the tests, and the one about the time of day (at the end): they aren't in Paper's API, so
 * the plugin asks for them by name.
 */
public final class ClientboundSetPassengersPacket {

    private final int vehicle;
    private final int[] passengers;

    public ClientboundSetPassengersPacket(Handle of) {
        vehicle = of.id;
        passengers = of.riders.clone();
    }

    public int vehicle() { return vehicle; }
    public int[] passengers() { return passengers; }

    /** What is behind a player: the server's own player. */
    public static final class Handle {
        public final int id;
        public int[] riders = {};
        public final Connection connection = new Connection();

        public Handle(int id) { this.id = id; }
    }

    public static final class Connection {
        public final List<ClientboundSetPassengersPacket> got = new ArrayList<>();
        /** The times of day this player's game was told, one after the other. */
        public final List<Long> times = new ArrayList<>();

        public void send(Object packet) {
            if (packet instanceof ClientboundSetTimePacket t) times.add(t.time);
            else got.add((ClientboundSetPassengersPacket) packet);
        }
    }

    /** What the server's players have in common with the plugin's. */
    public interface Handled { Handle getHandle(); }
}

/** What time of day it is. */
final class ClientboundSetTimePacket {
    final long time;

    public ClientboundSetTimePacket(long age, long time, boolean goesOn) {
        if (goesOn || time < 0 || time >= 24000) throw new IllegalArgumentException(age + " " + time + " " + goesOn);
        this.time = time;
    }
}
