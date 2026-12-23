package com.mythicpowers.fx;

import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Collection;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Lets something ride a player in a game without the server knowing about it (2.8.0, for Aura).
 * <p>
 * A game puts everything that rides somebody exactly onto them, every frame. So an orb that rides its player never lags behind,
 * whatever their connection is like. Only tell the player's own game: Minecraft doesn't show the name over somebody whom something
 * rides (LivingEntityRenderer.shouldShowName), so everybody else would see no name anymore. It also doesn't let anything push them, which
 * nobody can change. For the server it must not ride: since 1.21.9 nothing can ride a player there, and a
 * player who carries something can't be teleported to another world, which would break other plugins' /spawn and /home. So the
 * games are only told so, with the message the server itself uses for boats and horses.
 * <p>
 * Paper's API has no way to send that message, so the server's own classes are asked by name. On a server where that doesn't work
 * create() gives null, and Aura moves its orbs with teleports instead.
 */
final class Riding {

    private final Method handle;
    private final Constructor<?> message;
    private final Field riders;
    private final Field connection;
    private final Method send;

    private Riding(Method handle, Constructor<?> message, Field riders, Field connection, Method send) {
        this.handle = handle;
        this.message = message;
        this.riders = riders;
        this.connection = connection;
        this.send = send;
    }

    /** @param anyone some player on this server. @return null if this server can't do it */
    static Riding create(Player anyone, Logger log) {
        try {
            Class<?> packet = Class.forName("net.minecraft.network.protocol.game.ClientboundSetPassengersPacket");
            Method handle = anyone.getClass().getMethod("getHandle");
            handle.setAccessible(true);
            Constructor<?> message = null;
            for (Constructor<?> c : packet.getConstructors()) {
                if (c.getParameterCount() == 1 && c.getParameterTypes()[0].isInstance(handle.invoke(anyone))) message = c;
            }
            Field riders = null;
            for (Field f : packet.getDeclaredFields()) {
                if (f.getType() == int[].class && !Modifier.isStatic(f.getModifiers())) riders = f;
            }
            Field connection = handle.invoke(anyone).getClass().getField("connection");
            Method send = null;
            for (Method m : connection.getType().getMethods()) {
                if (m.getName().equals("send") && m.getParameterCount() == 1 && m.getParameterTypes()[0].isAssignableFrom(packet)) send = m;
            }
            if (message == null || riders == null || send == null) throw new NoSuchMethodException("this server's classes are different");
            riders.setAccessible(true);
            send.setAccessible(true);
            return new Riding(handle, message, riders, connection, send);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
            log.log(Level.INFO, "The orbs next to players can't ride them on this server, so they are moved after them instead (" + ex + ").");
            return null;
        }
    }

    /**
     * Tells these players' games that these things ride this player, next to what really does. Things a game doesn't know (because
     * they are hidden from that player) are left out by the game itself.
     */
    void sit(Player player, Collection<? extends Entity> things, Collection<Player> viewers) throws ReflectiveOperationException {
        if (viewers.isEmpty()) return;
        Object packet = message.newInstance(handle.invoke(player));
        int[] real = (int[]) riders.get(packet);
        int[] all = java.util.Arrays.copyOf(real, real.length + things.size());
        int i = real.length;
        for (Entity e : things) all[i++] = e.getEntityId();
        riders.set(packet, all);
        for (Player v : viewers) {
            Object to = connection.get(handle.invoke(v));
            if (to != null) send.invoke(to, packet);
        }
    }
}
