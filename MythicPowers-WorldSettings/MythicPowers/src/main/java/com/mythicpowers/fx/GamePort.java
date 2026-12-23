package com.mythicpowers.fx;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.util.ReferenceCountUtil;
import net.kyori.adventure.key.Key;

import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

/**
 * Hands out the resource pack through the game's own port (2.1.0), so nothing else has to be open: whoever can join the
 * server can also download the pack. A new connection that starts like a web request ("GET ") gets the pack and is closed;
 * everything else is a player and goes on to Minecraft untouched.
 * <p>
 * Paper tells its plugins about new connections through a class that isn't part of its public API
 * (ChannelInitializeListenerHolder), so it is asked by name: on a server that doesn't have it, making a GamePort fails and
 * SoundPack uses sounds.port instead. The same goes for servers behind a proxy (Velocity, BungeeCord): there the players'
 * games reach the proxy, not this port, the download fails, and SoundPack tries the next way.
 */
final class GamePort implements AutoCloseable {

    private static final Key NAME = Key.key("mythicpowers", "resource-pack");
    private static final String HANDLER = "mythicpowers_resource_pack";
    private static final String REQUEST = "GET ";
    /** The longest request it reads (a game's is well under 1 KB). */
    private static final int LONGEST = 8192;
    /** The pack is sent in pieces, so many downloads at once need little memory. */
    private static final int PIECE = 64 * 1024;

    private final Class<?> holder;
    /** What is handed out right now (null = nothing: every connection goes straight to Minecraft). */
    private volatile byte[] pack;

    GamePort() throws ReflectiveOperationException {
        holder = Class.forName("io.papermc.paper.network.ChannelInitializeListenerHolder");
        Class<?> type = Class.forName("io.papermc.paper.network.ChannelInitializeListener");
        Object listener = Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
            String called = method.getName();
            if (called.equals("hashCode")) return System.identityHashCode(proxy);
            if (called.equals("equals")) return proxy == args[0];
            if (called.equals("toString")) return "MythicPowers' resource pack";
            // afterInitChannel(channel): somebody connected
            if (pack != null && args != null && args.length == 1 && args[0] instanceof Channel channel) {
                try {
                    channel.pipeline().addFirst(HANDLER, new Door());
                } catch (RuntimeException ignored) {
                    // then this connection is a player's like any other
                }
            }
            return null;
        });
        holder.getMethod("addListener", Key.class, type).invoke(null, NAME, listener);
    }

    /** What it hands out from now on (null = nothing). */
    void hand(byte[] zip) {
        pack = zip;
    }

    @Override
    public void close() {
        pack = null;
        try {
            holder.getMethod("removeListener", Key.class).invoke(null, NAME);
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            // it hands out nothing anymore either way
        }
    }

    /** Stands first in line at one new connection and looks at how it starts. */
    private final class Door extends ChannelInboundHandlerAdapter {

        /** What came so far, while it could still become a web request. */
        private ByteBuf waiting;
        private boolean answered;

        @Override
        public void channelRead(ChannelHandlerContext ctx, Object msg) {
            if (answered) {
                ReferenceCountUtil.release(msg);
                return;
            }
            if (!(msg instanceof ByteBuf piece)) {
                letIn(ctx, msg);
                return;
            }
            ByteBuf all = piece;
            if (waiting != null) {
                all = ctx.alloc().buffer(waiting.readableBytes() + piece.readableBytes());
                all.writeBytes(waiting).writeBytes(piece);
                waiting.release();
                piece.release();
                waiting = null;
            }
            byte[] zip = pack;
            if (zip == null || !request(all)) {
                letIn(ctx, all);
                return;
            }
            String head = all.toString(StandardCharsets.US_ASCII);
            if (!head.contains("\r\n\r\n") && head.length() < LONGEST) {
                // the rest of the request is still on its way
                waiting = all;
                return;
            }
            all.release();
            answered = true;
            answer(ctx, head, zip);
        }

        /** Does it start like "GET " (as far as it is here)? A player's first bytes are a length and then 0, never "GE". */
        private boolean request(ByteBuf all) {
            int n = Math.min(REQUEST.length(), all.readableBytes());
            for (int i = 0; i < n; i++) {
                if (all.getByte(all.readerIndex() + i) != REQUEST.charAt(i)) return false;
            }
            return true;
        }

        /** A player: what they sent goes on to Minecraft, and this handler steps out of the way for good. */
        private void letIn(ChannelHandlerContext ctx, Object msg) {
            ctx.fireChannelRead(msg);
            if (!ctx.isRemoved()) ctx.pipeline().remove(this);
        }

        private void answer(ChannelHandlerContext ctx, String head, byte[] zip) {
            // Minecraft closes a connection that is silent for 30 seconds, and a slow download takes longer than that
            if (ctx.pipeline().get("timeout") != null) ctx.pipeline().remove("timeout");
            // (but nobody can keep one open forever)
            ctx.executor().schedule(() -> {
                ctx.close();
            }, 10, TimeUnit.MINUTES);
            String[] first = head.split("\r\n", 2)[0].split(" ");
            boolean found = first.length > 1 && PackHost.isPack(first[1]);
            String reply = "HTTP/1.1 " + (found ? "200 OK" : "404 Not Found") + "\r\nContent-Type: application/zip\r\n"
                    + "Content-Length: " + (found ? zip.length : 0) + "\r\nConnection: close\r\n\r\n";
            ctx.writeAndFlush(Unpooled.copiedBuffer(reply, StandardCharsets.US_ASCII))
                    .addListener((ChannelFutureListener) done -> {
                        if (done.isSuccess() && found) send(ctx, zip, 0);
                        else ctx.close();
                    });
        }

        /** The next piece of the pack, once the one before is on its way. */
        private void send(ChannelHandlerContext ctx, byte[] zip, int at) {
            if (at >= zip.length) {
                ctx.close();
                return;
            }
            int size = Math.min(PIECE, zip.length - at);
            ctx.writeAndFlush(Unpooled.wrappedBuffer(zip, at, size)).addListener((ChannelFutureListener) done -> {
                if (done.isSuccess()) send(ctx, zip, at + size);
                else ctx.close();
            });
        }

        @Override
        public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
            // somebody stopped their download: nothing Minecraft has to know about
            if (answered) ctx.close();
            else ctx.fireExceptionCaught(cause);
        }

        @Override
        public void handlerRemoved(ChannelHandlerContext ctx) {
            if (waiting != null) {
                waiting.release();
                waiting = null;
            }
        }
    }
}
