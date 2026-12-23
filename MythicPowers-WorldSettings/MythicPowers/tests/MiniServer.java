package com.mythicpowers.test;

import com.mythicpowers.MythicPowers;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.ComponentLike;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.kyori.adventure.title.Title;
import net.minecraft.network.protocol.game.ClientboundSetPassengersPacket;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.Server;
import org.bukkit.Tag;
import org.bukkit.UnsafeValues;
import org.bukkit.World;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.command.PluginCommand;
import org.bukkit.damage.DamageSource;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginDescriptionFile;
import org.bukkit.plugin.PluginManager;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitScheduler;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;

import java.io.File;
import java.io.InputStream;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

/**
 * A tiny pretend server: a flat world with a few blocks in it, players and mobs that fall, are pushed and get hurt, menus and a
 * clock. Enough to start the whole plugin and play with it, much faster than a real server. Like a real one it refuses what makes
 * no sense (a place that is no number, a health of 30). It is no Minecraft: how things look has to be seen in the game.
 */
public final class MiniServer {

    // ------------------------------------------------------------------ the clock

    private record Job(int id, int[] at, long every, Runnable what) {}

    private final List<Job> jobs = new ArrayList<>();
    private int ids;
    public int tick;
    /** Everything that went wrong in a task or an event, like the red lines in a console. */
    public final List<Throwable> errors = new ArrayList<>();
    public final List<String> log = new ArrayList<>();

    private BukkitTask task(Runnable what, long in, long every) {
        Job job = new Job(++ids, new int[]{tick + (int) Math.max(1, in)}, every, what);
        jobs.add(job);
        return Fake.of(BukkitTask.class, Map.of("cancel", a -> jobs.remove(job), "getTaskId", a -> job.id()));
    }

    /** The how manieth thing from now on that can't be put into the world (0: all can). */
    public int refuses;

    public void ticks(int n) {
        for (int i = 0; i < n; i++) {
            tick++;
            for (Thing t : List.copyOf(things)) t.fall();
            for (Job j : List.copyOf(jobs)) {
                if (j.at()[0] > tick || !jobs.contains(j)) continue;
                if (j.every() > 0) j.at()[0] = tick + (int) j.every();
                else jobs.remove(j);
                attempt(j.what());
            }
            for (Thing t : things) if (t instanceof Human h) for (Object o : h.unseen) if (o instanceof Player) h.missing++;
        }
    }

    /** The same as fast as on a real server, for what goes by the clock (messages above the hotbar, silences...). */
    public void slowly(int n) {
        for (int i = 0; i < n; i++) {
            ticks(1);
            try {
                Thread.sleep(50);
            } catch (InterruptedException ex) {
                return;
            }
        }
    }

    private void attempt(Runnable what) {
        try {
            what.run();
        } catch (RuntimeException | Error ex) {
            errors.add(ex);
        }
    }

    // ------------------------------------------------------------------ the world

    private final Map<String, Material> blocks = new HashMap<>();
    public final List<Thing> things = new ArrayList<>();
    /** What time of day it was when the server started. */
    public int day = 6000;
    public final World world = world("world");
    public final World other = world("world_nether");
    /** The ground: everything below is stone, everything above air. */
    public static final int GROUND = 64;

    public void block(int x, int y, int z, Material type) {
        blocks.put(x + "," + y + "," + z, type);
    }

    public void clear() {
        blocks.clear();
    }

    private Material at(int x, int y, int z) {
        Material m = blocks.isEmpty() ? null : blocks.get(x + "," + y + "," + z);
        return m != null ? m : y < GROUND ? Material.STONE : Material.AIR;
    }

    /** How high a block is (0 = nothing to stand on). */
    private static double height(Material m) {
        if (m == Material.AIR || m == Material.SNOW || m == Material.WATER) return 0;
        String n = m.name();
        return n.endsWith("_SLAB") ? 0.5 : n.endsWith("_CARPET") ? 0.0625 : 1;
    }

    private boolean collides(BoundingBox box) {
        for (int x = (int) Math.floor(box.getMinX()); x <= Math.floor(box.getMaxX()); x++) {
            for (int y = (int) Math.floor(box.getMinY()); y <= Math.floor(box.getMaxY()); y++) {
                for (int z = (int) Math.floor(box.getMinZ()); z <= Math.floor(box.getMaxZ()); z++) {
                    double h = height(at(x, y, z));
                    if (h > 0 && box.getMinY() < y + h && box.getMaxY() > y && box.getMinX() < x + 1 && box.getMaxX() > x && box.getMinZ() < z + 1 && box.getMaxZ() > z) return true;
                }
            }
        }
        return false;
    }

    private static void finite(Object... numbers) {
        for (Object o : numbers) {
            if (o instanceof Number n && !Double.isFinite(n.doubleValue())) throw new IllegalArgumentException("not a number: " + Arrays.toString(numbers));
        }
    }

    private RayTraceResult ray(Location from, Vector way, double length, boolean wet) {
        finite(from.getX(), from.getY(), from.getZ(), way.getX(), way.getY(), way.getZ(), length);
        if (way.lengthSquared() == 0) throw new IllegalArgumentException("Direction's magnitude (0) need to be greater than 0");
        // from one block to the next, along the way
        Vector d = way.clone().normalize();
        Vector p = from.toVector();
        double[] at = {p.getX(), p.getY(), p.getZ()};
        double[] dir = {d.getX(), d.getY(), d.getZ()};
        int[] cell = {p.getBlockX(), p.getBlockY(), p.getBlockZ()};
        double[] next = new double[3];
        for (int i = 0; i < 3; i++) next[i] = dir[i] == 0 ? Double.MAX_VALUE : (cell[i] + (dir[i] > 0 ? 1 : 0) - at[i]) / dir[i];
        for (double gone = 0; gone <= length; ) {
            Material m = at(cell[0], cell[1], cell[2]);
            double h = m == Material.WATER && wet ? 0.875 : height(m);
            if (h > 0) {
                BoundingBox box = new BoundingBox(cell[0], cell[1], cell[2], cell[0] + 1, cell[1] + h, cell[2] + 1);
                double hit = enters(box, p, d, length);
                if (hit >= 0) return new RayTraceResult(p.clone().add(d.clone().multiply(hit)), block(from.getWorld(), cell[0], cell[1], cell[2]), BlockFace.UP);
            }
            int axis = next[0] <= next[1] && next[0] <= next[2] ? 0 : next[1] <= next[2] ? 1 : 2;
            gone = next[axis];
            cell[axis] += dir[axis] > 0 ? 1 : -1;
            next[axis] += Math.abs(1 / dir[axis]);
        }
        return null;
    }

    /** How far away something that flies this way enters a box (0 = it is in it), or -1. */
    private static double enters(BoundingBox box, Vector p, Vector d, double length) {
        double[] from = {p.getX(), p.getY(), p.getZ()}, way = {d.getX(), d.getY(), d.getZ()};
        double[] min = {box.getMinX(), box.getMinY(), box.getMinZ()}, max = {box.getMaxX(), box.getMaxY(), box.getMaxZ()};
        double in = 0, out = length;
        for (int i = 0; i < 3; i++) {
            if (Math.abs(way[i]) < 1e-12) {
                if (from[i] < min[i] || from[i] >= max[i]) return -1;
                continue;
            }
            double a = (min[i] - from[i]) / way[i], b = (max[i] - from[i]) / way[i];
            in = Math.max(in, Math.min(a, b));
            out = Math.min(out, Math.max(a, b));
        }
        return in <= out ? in : -1;
    }

    private RayTraceResult rayEntity(Location from, Vector way, double length, double size, Predicate<Entity> which) {
        if (way.lengthSquared() == 0) throw new IllegalArgumentException("Direction's magnitude (0) need to be greater than 0");
        Entity best = null;
        double near = Double.MAX_VALUE;
        for (Thing t : things) {
            if (t.world != from.getWorld() || which != null && !which.test(t.entity)) continue;
            double d = enters(t.box().expand(size), from.toVector(), way.clone().normalize(), length);
            if (d >= 0 && d < near) {
                near = d;
                best = t.entity;
            }
        }
        return best == null ? null : new RayTraceResult(from.toVector().add(way.clone().normalize().multiply(near)), best);
    }

    private Block block(World w, int x, int y, int z) {
        Material m = at(x, y, z);
        double h = m == Material.SNOW ? 0.125 : height(m);
        return Fake.of(Block.class, Map.of("getType", a -> m, "getX", a -> x, "getY", a -> y, "getZ", a -> z, "getWorld", a -> w, "isPassable", a -> height(m) == 0,
                "isLiquid", a -> m == Material.WATER, "getLightFromSky", a -> (byte) 15, "getBoundingBox", a -> h == 0 ? new BoundingBox() : new BoundingBox(x, y, z, x + 1, y + h, z + 1),
                "getLocation", a -> new Location(w, x, y, z)));
    }

    @SuppressWarnings("unchecked")
    private World world(String name) {
        World[] me = new World[1];
        UUID id = UUID.randomUUID();
        Map<String, Fake.Does> does = new HashMap<>();
        does.put("getName", a -> name);
        does.put("getUID", a -> id);
        does.put("toString", a -> name);
        does.put("getEnvironment", a -> name.endsWith("nether") ? World.Environment.NETHER : World.Environment.NORMAL);
        does.put("getPVP", a -> true);
        does.put("getMaxHeight", a -> 320);
        does.put("getTime", a -> (long) (day + tick) % 24000);
        does.put("getFullTime", a -> (long) (day + tick));
        does.put("getGameTime", a -> (long) tick);
        does.put("getPlayers", a -> players(me[0]));
        does.put("getBlockAt", a -> a[0] instanceof Location l ? block(me[0], l.getBlockX(), l.getBlockY(), l.getBlockZ()) : block(me[0], (Integer) a[0], (Integer) a[1], (Integer) a[2]));
        // (like Minecraft, which doesn't mind a rounding error)
        does.put("hasCollisionsIn", a -> collides(((BoundingBox) a[0]).clone().expand(-1e-7)));
        does.put("rayTraceBlocks", a -> ray((Location) a[0], (Vector) a[1], (Double) a[2], a.length > 3 && a[3] == org.bukkit.FluidCollisionMode.ALWAYS));
        does.put("rayTraceEntities", a -> rayEntity((Location) a[0], (Vector) a[1], (Double) a[2], (Double) a[3], (Predicate<Entity>) a[4]));
        does.put("rayTrace", a -> {
            Location from = (Location) a[0];
            RayTraceResult b = ray(from, (Vector) a[1], (Double) a[2], a[3] == org.bukkit.FluidCollisionMode.ALWAYS);
            double length = b == null ? (Double) a[2] : b.getHitPosition().distance(from.toVector());
            RayTraceResult e = rayEntity(from, (Vector) a[1], length, (Double) a[5], (Predicate<Entity>) a[6]);
            return e != null ? e : b;
        });
        does.put("getNearbyLivingEntities", a -> {
            Location c = (Location) a[0];
            finite(c.getX(), c.getY(), c.getZ(), a[1]);
            double r = (Double) a[1];
            List<Entity> out = new ArrayList<>();
            for (Thing t : things) {
                if (t.living() && t.world == me[0] && t.box().overlaps(BoundingBox.of(c, r, r, r))) out.add(t.entity);
            }
            return out;
        });
        does.put("getNearbyEntities", a -> {
            List<Entity> out = new ArrayList<>();
            for (Thing t : things) if (t.world == me[0] && t.box().overlaps(BoundingBox.of((Location) a[0], (Double) a[1], (Double) a[2], (Double) a[3]))) out.add(t.entity);
            return out;
        });
        does.put("spawn", a -> {
            Location l = (Location) a[0];
            finite(l.getX(), l.getY(), l.getZ());
            if (refuses > 0 && --refuses == 0) throw new IllegalStateException("the world refuses");
            Thing t = new Thing((Class<? extends Entity>) a[1], l, "display");
            if (a.length > 2 && a[2] instanceof Consumer<?> c) ((Consumer<Object>) c).accept(t.entity);
            things.add(t);
            return t.entity;
        });
        does.put("dropItemNaturally", a -> {
            dropped.add((ItemStack) a[1]);
            return null;
        });
        me[0] = Fake.of(World.class, does);
        return me[0];
    }

    /** Items that lie on the ground. */
    public final List<ItemStack> dropped = new ArrayList<>();

    private List<Player> players(World in) {
        List<Player> out = new ArrayList<>();
        for (Thing t : things) if (t.entity instanceof Player p && (in == null || t.world == in)) out.add(p);
        return out;
    }

    // ------------------------------------------------------------------ everything in it

    /** An entity: a player, a mob, or one of the displays that effects are made of. What is set can be read again. */
    public class Thing {
        final Class<? extends Entity> type;
        public final Entity entity;
        public final String name;
        final UUID id;
        public World world;
        public double x, y, z;
        float yaw, pitch;
        public Vector v = new Vector();
        boolean valid = true;
        public double health = 20, absorption;
        Entity killer;
        final Map<String, Object> set = new HashMap<>();
        private final PersistentDataContainer data;
        private final Map<PotionEffectType, PotionEffect> effects = new HashMap<>();

        Thing(Class<? extends Entity> type, Location at, String name) {
            this(type, at, name, UUID.randomUUID(), Stack.data());
        }

        Thing(Class<? extends Entity> type, Location at, String name, UUID id, PersistentDataContainer data) {
            this.type = type;
            this.name = name;
            this.id = id;
            this.data = data;
            put(at);
            entity = (Entity) Proxy.newProxyInstance(MiniServer.class.getClassLoader(), type == Player.class ? new Class<?>[]{type, ClientboundSetPassengersPacket.Handled.class}
                    : new Class<?>[]{type}, (me, m, a) -> does(m, a == null ? new Object[0] : a));
        }

        void put(Location at) {
            World was = world;
            finite(at.getX(), at.getY(), at.getZ(), at.getYaw(), at.getPitch());
            world = at.getWorld();
            x = at.getX();
            y = at.getY();
            z = at.getZ();
            yaw = at.getYaw();
            pitch = at.getPitch();
            if (was != world && this instanceof Human h && h.online) h.anew();
        }

        public Location at() {
            return new Location(world, x, y, z, yaw, pitch);
        }

        /** True for a text in the letters that are pictures of light (LightFont). */
        private static boolean picture(Object text) {
            return text instanceof Component c && c.font() != null && c.font().asString().equals("mythicpowers:light");
        }

        boolean living() {
            return LivingEntity.class.isAssignableFrom(type);
        }

        /** What changes how big, fast or strong they are, by attribute and name. */
        public final Map<Object, Map<NamespacedKey, org.bukkit.attribute.AttributeModifier>> modifiers = new HashMap<>();

        /** An attribute: what it is by itself, and what changes it. The same change twice is a mistake, like on a real server. */
        private AttributeInstance attribute(org.bukkit.attribute.Attribute what) {
            Map<NamespacedKey, org.bukkit.attribute.AttributeModifier> mine = modifiers.computeIfAbsent(what, w -> new HashMap<>());
            double base = what == org.bukkit.attribute.Attribute.MAX_HEALTH ? 20 : what == org.bukkit.attribute.Attribute.SCALE ? 1 : what == org.bukkit.attribute.Attribute.MOVEMENT_SPEED ? 0.1 : 0;
            return Fake.of(AttributeInstance.class, Map.of("getValue", x -> {
                double all = base, more = 0;
                for (var m : mine.values()) {
                    if (m.getOperation() == org.bukkit.attribute.AttributeModifier.Operation.ADD_NUMBER) all += m.getAmount();
                    else more += m.getAmount();
                }
                return all * (1 + more);
            }, "getBaseValue", x -> base, "addTransientModifier", x -> {
                var m = (org.bukkit.attribute.AttributeModifier) x[0];
                if (mine.putIfAbsent(m.getKey(), m) != null) throw new IllegalArgumentException("Modifier is already applied on this attribute!");
                return null;
            }, "removeModifier", x -> {
                mine.remove(x[0] instanceof org.bukkit.attribute.AttributeModifier m ? m.getKey() : x[0]);
                return null;
            }, "getModifiers", x -> List.copyOf(mine.values())));
        }

        /** How big they are compared with usual. */
        public double scale() {
            double all = 1;
            for (var m : modifiers.getOrDefault(org.bukkit.attribute.Attribute.SCALE, Map.of()).values()) all += m.getAmount();
            return all;
        }

        /** True if something still changes them. */
        public boolean changed() {
            return modifiers.values().stream().anyMatch(m -> !m.isEmpty());
        }

        BoundingBox box() {
            double half = 0.3 * scale(), tall = 1.8 * scale();
            return living() ? new BoundingBox(x - half, y, z - half, x + half, y + tall, z + half) : new BoundingBox(x, y, z, x, y, z);
        }

        public boolean ground() {
            double half = 0.3 * scale() - 0.01;
            return collides(new BoundingBox(x - half, y - 0.01, z - half, x + half, y, z + half));
        }

        /** The top of what is right under its feet. */
        private double floor() {
            double best = y - 0.1;
            for (int cx = (int) Math.floor(x - 0.3); cx <= Math.floor(x + 0.3); cx++) {
                for (int cz = (int) Math.floor(z - 0.3); cz <= Math.floor(z + 0.3); cz++) {
                    for (int cy = (int) Math.floor(y) - 1; cy <= Math.floor(y); cy++) {
                        double h = height(MiniServer.this.at(cx, cy, cz));
                        if (h > 0 && cy + h <= y + 1e-6) best = Math.max(best, cy + h);
                    }
                }
            }
            return best;
        }

        /** How far they have fallen by now, and how much falls have hurt them in all. */
        double falling;
        public double fell;
        /**
         * For how many ticks they have been in the air now without coming down, and the most so far. A server that doesn't allow flying
         * (allow-flight in server.properties, the default) throws out every player for whom it is more than 80.
         */
        private int floats;
        public int floated;

        /** A tick of falling and sliding. */
        void fall() {
            if (org.bukkit.entity.Projectile.class.isAssignableFrom(type)) {
                // (arrows fly on until something takes them away)
                x += v.getX();
                y += v.getY();
                z += v.getZ();
                return;
            }
            if (!living() || health <= 0 || Boolean.TRUE.equals(set.get("Flying"))) return;
            double from = y;
            for (int axis = 0; axis < 3; axis++) {
                double left = axis == 0 ? v.getY() : axis == 1 ? v.getX() : v.getZ();
                while (Math.abs(left) > 1e-9) {
                    double part = Math.max(-0.1, Math.min(0.1, left));
                    BoundingBox to = box().shift(axis == 1 ? part : 0, axis == 0 ? part : 0, axis == 2 ? part : 0);
                    if (collides(to)) {
                        if (axis == 0 && part < 0) y = floor();
                        if (axis == 0) v.setY(0);
                        break;
                    }
                    if (axis == 0) y += part;
                    else if (axis == 1) x += part;
                    else z += part;
                    left -= part;
                }
            }
            boolean ground = ground();
            // (like ServerGamePacketListenerImpl.noBlocksAround)
            floats = y - from < -0.03125 || collides(box().expand(0.0625, 0.0625, 0.0625, 0.0625, 0.6125, 0.0625)) ? 0 : floats + 1;
            floated = Math.max(floated, floats);
            if (y < from) falling += from - y;
            if (ground) {
                // (three blocks are nothing, every further one is half a heart)
                double far = falling;
                falling = 0;
                if (far > 3.5 && set.get("GameMode") != GameMode.CREATIVE) {
                    EntityDamageEvent e = new EntityDamageEvent(entity, EntityDamageEvent.DamageCause.FALL, DamageSource.builder(org.bukkit.damage.DamageType.FALL).build(), Math.ceil(far - 3));
                    call(e);
                    if (!e.isCancelled()) {
                        fell += e.getFinalDamage();
                        health -= e.getFinalDamage();
                        if (health <= 0) die(e.getDamageSource());
                    }
                }
            }
            v.setX(v.getX() * (ground ? 0.55 : 0.91));
            v.setZ(v.getZ() * (ground ? 0.55 : 0.91));
            v.setY(ground && v.getY() <= 0 ? 0 : (v.getY() - 0.08) * 0.98);
        }

        void die(DamageSource source) {
            health = 0;
            if (entity instanceof Player p) call(new PlayerDeathEvent(p, source, new ArrayList<>(), 0, Component.text(name + " died"), true));
            else call(new EntityDeathEvent((LivingEntity) entity, source, new ArrayList<>()));
            if (!(entity instanceof Player)) {
                valid = false;
                things.remove(this);
            }
        }

        void damage(double amount, DamageSource source) {
            finite(amount);
            Entity by = source == null ? null : source.getCausingEntity();
            if (health <= 0 || set.get("GameMode") == GameMode.CREATIVE) return;
            EntityDamageEvent e = by == null ? new EntityDamageEvent(entity, EntityDamageEvent.DamageCause.CUSTOM, source, amount)
                    : new EntityDamageByEntityEvent(by, entity, EntityDamageEvent.DamageCause.MAGIC, source, amount);
            call(e);
            if (e.isCancelled()) return;
            double left = e.getFinalDamage();
            double soaked = Math.min(absorption, left);
            absorption -= soaked;
            health -= left - soaked;
            if (by instanceof Player) killer = by;
            if (health <= 0) die(source);
        }

        Object does(Method m, Object[] a) {
            String n = m.getName();
            switch (n) {
                case "getLocation" -> {
                    if (a.length == 0) return at();
                    Location l = (Location) a[0];
                    l.setWorld(world);
                    l.set(x, y, z);
                    l.setYaw(yaw);
                    l.setPitch(pitch);
                    return l;
                }
                case "getEyeLocation" -> { return at().add(0, eye(), 0); }
                case "getEyeHeight" -> { return eye(); }
                case "getWorld" -> { return world; }
                case "getX" -> { return x; }
                case "getY" -> { return y; }
                case "getZ" -> { return z; }
                case "teleport" -> {
                    World was = world;
                    put(((Location) a[0]));
                    v = new Vector();
                    if (was != world && entity instanceof Player p) call(new PlayerChangedWorldEvent(p, was));
                    return true;
                }
                case "getVelocity" -> { return v.clone(); }
                case "setVelocity" -> {
                    Vector to = (Vector) a[0];
                    finite(to.getX(), to.getY(), to.getZ());
                    v = to.clone();
                    return null;
                }
                case "getBoundingBox" -> { return box(); }
                case "getHeight" -> { return living() ? 1.8 * scale() : 0.0; }
                case "getWidth" -> { return living() ? 0.6 * scale() : 0.0; }
                case "setFallDistance" -> {
                    falling = ((Number) a[0]).doubleValue();
                    return null;
                }
                case "getFallDistance" -> { return (float) falling; }
                case "getShooter" -> { return set.get("Shooter"); }
                case "isOnGround" -> { return ground(); }
                case "isValid" -> { return valid && (health > 0 || !living()); }
                case "isDead" -> { return !valid || living() && health <= 0; }
                case "remove" -> {
                    valid = false;
                    things.remove(this);
                    return null;
                }
                case "getUniqueId" -> { return id; }
                case "isVisibleByDefault" -> { return !Boolean.FALSE.equals(set.get("VisibleByDefault")); }
                case "setRotation" -> {
                    yaw = (Float) a[0];
                    pitch = (Float) a[1];
                    return null;
                }
                case "getName" -> { return name; }
                case "getEntityId" -> { return System.identityHashCode(this); }
                case "getPersistentDataContainer" -> { return data; }
                case "getHealth" -> { return health; }
                case "setHealth" -> {
                    double h = (Double) a[0];
                    if (!(h >= 0 && h <= 20)) throw new IllegalArgumentException("Health value (" + h + ") must be between 0 and 20.0");
                    health = h;
                    return null;
                }
                case "getAbsorptionAmount" -> { return absorption; }
                case "setAbsorptionAmount" -> {
                    absorption = (Double) a[0];
                    return null;
                }
                case "getAttribute" -> { return attribute((org.bukkit.attribute.Attribute) a[0]); }
                case "damage" -> {
                    damage((Double) a[0], a.length > 1 && a[1] instanceof DamageSource s ? s : null);
                    return null;
                }
                case "getKiller" -> { return killer; }
                case "addPotionEffect" -> { return effects.put(((PotionEffect) a[0]).getType(), (PotionEffect) a[0]) == null; }
                case "getPotionEffect" -> { return effects.get((PotionEffectType) a[0]); }
                case "hasPotionEffect" -> { return effects.containsKey((PotionEffectType) a[0]); }
                case "removePotionEffect" -> {
                    effects.remove((PotionEffectType) a[0]);
                    return null;
                }
                case "getActivePotionEffects" -> { return List.copyOf(effects.values()); }
                case "hasLineOfSight" -> {
                    Location from = at().add(0, eye(), 0);
                    Location to = a[0] instanceof Entity e ? e.getLocation().add(0, 1.6, 0) : (Location) a[0];
                    Vector way = to.toVector().subtract(from.toVector());
                    return way.lengthSquared() < 1e-6 || ray(from, way, way.length(), false) == null;
                }
                case "getServer" -> { return Bukkit.getServer(); }
                case "setTransformation" -> {
                    Transformation t = (Transformation) a[0];
                    finite(t.getTranslation().x, t.getTranslation().y, t.getTranslation().z, t.getScale().x, t.getScale().y, t.getScale().z, t.getLeftRotation().x,
                            t.getLeftRotation().y, t.getLeftRotation().z, t.getLeftRotation().w);
                }
                case "setTeleportDuration" -> {
                    int d = (Integer) a[0];
                    if (d < 0 || d > 59) throw new IllegalArgumentException("duration (" + d + ") cannot be lower than 0 or higher than 59");
                }
                case "text" -> {
                    if (a.length == 0) return set.getOrDefault("Text", Component.empty());
                    if (picture(set.get("Text")) && !picture(a[0])) errors.add(new IllegalStateException("a picture of light turned into plain letters"));
                    set.put("Text", a[0]);
                    return null;
                }
                case "setBackgroundColor" -> {
                    if (picture(set.get("Text")) && a[0] instanceof org.bukkit.Color c && c.getAlpha() > 0) errors.add(new IllegalStateException("a flat panel behind a picture of light"));
                }
                default -> { }
            }
            Object more = more(n, a);
            if (more != NOT) return more;
            if (n.startsWith("set") && a.length == 1) {
                set.put(n.substring(3), a[0]);
                return null;
            }
            if (a.length == 0 && (n.startsWith("get") || n.startsWith("is"))) {
                Object was = set.get(n.substring(n.startsWith("get") ? 3 : 2));
                if (was != null) return was;
            }
            Object same = Fake.same(entity, m, a.length == 0 ? null : a, type);
            return same != null ? n.equals("toString") ? name : same : Fake.nothing(m);
        }

        double eye() {
            return living() ? (Boolean.TRUE.equals(set.get("Sneaking")) ? 1.27 : 1.62) * scale() : 0;
        }

        Object more(String method, Object[] a) {
            return NOT;
        }
    }

    private static final Object NOT = new Object();

    /** An arrow (or something else that flies) of somebody's. */
    public Thing shot(Class<? extends org.bukkit.entity.Projectile> what, Human by, Location from, Vector v) {
        Thing t = new Thing(what, from, "shot");
        t.v = v;
        t.set.put("Shooter", by == null ? null : by.p);
        things.add(t);
        return t;
    }

    public Thing mob(double x, double z) {
        Thing t = new Thing(org.bukkit.entity.Zombie.class, new Location(world, x, GROUND, z), "zombie");
        things.add(t);
        return t;
    }

    // ------------------------------------------------------------------ players

    /** A player who writes down what they see. */
    public final class Human extends Thing {
        public final Player p;
        public final List<String> chat = new ArrayList<>();
        public final List<String> hotbar = new ArrayList<>();
        public final List<String> titles = new ArrayList<>();
        public final List<BossBar> bars = new ArrayList<>();
        public final List<Component> sent = new ArrayList<>();
        /** What they were told to see or not to see. */
        final java.util.Set<Object> unseen = new java.util.HashSet<>(), shown = new java.util.HashSet<>();
        /** Players the server didn't show them when it was time to (PlayerTrackEntityEvent): it asks again only when they are shown anew. */
        final java.util.Set<Object> gone = new java.util.HashSet<>();
        /** For how many ticks somebody was missing in their player list (TAB): whoever is hidden from them isn't in it. */
        public int missing;

        /** True if this player is in their game. */
        public boolean shows(Human o) { return p.canSee(o.p) && !gone.contains(o.p); }

        /** They are in another world now: whoever is there gets to see them, and they whoever is there. */
        void anew() {
            for (Thing t : List.copyOf(things)) if (t instanceof Human o && o != this) {
                gone.remove(o.p);
                o.gone.remove(p);
                if (o.world != world) continue;
                track(o.p);
                o.track(p);
            }
        }

        private void track(Entity o) {
            if (call(new io.papermc.paper.event.player.PlayerTrackEntityEvent(p, o)).isCancelled()) gone.add(o);
            else gone.remove(o);
        }
        public final ClientboundSetPassengersPacket.Handle handle = new ClientboundSetPassengersPacket.Handle(System.identityHashCode(this));
        /** The resource packs their game was told to get: where each one is, and its checksum. */
        public final List<Map.Entry<String, byte[]>> packs = new ArrayList<>();
        /** Their game says yes to them, and has them a moment later. */
        public boolean takesPacks = true;
        /** How often a particle was sent to them alone. */
        public int dust;
        public final Bag bag;
        /** The time of day in their game: so much later than in their world, or always this one. */
        public long time;
        public boolean relative = true;
        boolean online = true;
        public boolean op;
        public InventoryView view;

        private Human(String name, UUID id, PersistentDataContainer data, Bag bag, Location at) {
            super(Player.class, at, name, id, data);
            this.bag = bag;
            p = (Player) entity;
            bag.owner = p;
            set.put("GameMode", GameMode.SURVIVAL);
            view = view(this, new Bag(null, 5, Component.text("Crafting"), InventoryType.CRAFTING), bag);
        }

        @Override
        Object more(String n, Object[] a) {
            switch (n) {
                case "isOnline" -> { return online; }
                case "getPlayer" -> { return p; }
                case "isOp" -> { return op; }
                case "hasPermission" -> { return op || a[0].equals("mythicpowers.use"); }
                case "getHandle" -> { return handle; }
                case "getTrackedBy" -> { return players(world).stream().filter(o -> o != p && o.canSee(p)).collect(java.util.stream.Collectors.toSet()); }
                case "spawnParticle" -> {
                    dust++;
                    return null;
                }
                case "playSound" -> {
                    // (whoever has the pack hears only what is in it)
                    if (plugin != null && plugin.sounds() != null && plugin.sounds().active() && plugin.sounds().skillBar(p)) {
                        for (Object x : a) if (x instanceof org.bukkit.Sound) errors.add(new IllegalStateException("one of Minecraft's own sounds"));
                    }
                    return null;
                }
                case "canSee" -> { return !unseen.contains(a[0]) && (shown.contains(a[0]) || !(a[0] instanceof Entity e) || e.isVisibleByDefault()); }
                case "hideEntity", "hidePlayer" -> {
                    shown.remove(a[1]);
                    unseen.add(a[1]);
                    return null;
                }
                case "showEntity", "showPlayer" -> {
                    unseen.remove(a[1]);
                    shown.add(a[1]);
                    if (a[1] instanceof Player o) track(o);
                    return null;
                }
                case "getPlayerTimeOffset" -> { return time; }
                case "isPlayerTimeRelative" -> { return relative; }
                case "setPlayerTime" -> {
                    time = (Long) a[0];
                    relative = (Boolean) a[1];
                    return null;
                }
                case "resetPlayerTime" -> {
                    time = 0;
                    relative = true;
                    return null;
                }
                case "getVirtualHost" -> { return java.net.InetSocketAddress.createUnresolved("play.example.com", 25565); }
                case "addResourcePack" -> {
                    packs.add(Map.entry((String) a[1], (byte[]) a[2]));
                    int in = 0;
                    for (var status : takesPacks ? List.of(PlayerResourcePackStatusEvent.Status.ACCEPTED, PlayerResourcePackStatusEvent.Status.DOWNLOADED,
                            PlayerResourcePackStatusEvent.Status.SUCCESSFULLY_LOADED) : List.<PlayerResourcePackStatusEvent.Status>of()) {
                        task(() -> {
                            if (online) call(new PlayerResourcePackStatusEvent(p, (UUID) a[0], status));
                        }, in += 3, 0);
                    }
                    return null;
                }
                case "sendMessage" -> {
                    if (a[a.length - 1] instanceof ComponentLike c) {
                        sent.add(c.asComponent());
                        chat.add(plain(c.asComponent()));
                    }
                    return null;
                }
                case "sendActionBar" -> {
                    hotbar.add(plain(((ComponentLike) a[0]).asComponent()));
                    return null;
                }
                case "showTitle" -> {
                    titles.add(plain(((Title) a[0]).title()) + " / " + plain(((Title) a[0]).subtitle()));
                    return null;
                }
                case "showBossBar" -> { return bars.add((BossBar) a[0]) ? null : null; }
                case "hideBossBar" -> { return bars.remove((BossBar) a[0]) ? null : null; }
                case "getInventory" -> { return bag.of(PlayerInventory.class); }
                case "getOpenInventory" -> { return view; }
                case "openInventory" -> {
                    if (!(a[0] instanceof Inventory inv)) return null;
                    close();
                    view = view(this, Bag.real(inv), bag);
                    call(new InventoryOpenEvent(view));
                    return view;
                }
                case "closeInventory" -> {
                    close();
                    return null;
                }
                case "kick" -> {
                    quit();
                    return null;
                }
                default -> { return NOT; }
            }
        }

        private void close() {
            if (view.getTopInventory().getType() == InventoryType.CRAFTING) return;
            InventoryView was = view;
            view = view(this, new Bag(null, 5, Component.text("Crafting"), InventoryType.CRAFTING), bag);
            call(new InventoryCloseEvent(was));
        }

        /** They die, whatever protects them. */
        public void kill() {
            die(DamageSource.builder(org.bukkit.damage.DamageType.GENERIC_KILL).build());
        }

        public void quit() {
            call(new PlayerQuitEvent(p, Component.empty(), PlayerQuitEvent.QuitReason.DISCONNECTED));
            online = false;
            valid = false;
            things.remove(this);
        }

        public void look(double yaw, double pitch) {
            this.yaw = (float) yaw;
            this.pitch = (float) pitch;
        }

        public void forget() {
            chat.clear();
            hotbar.clear();
            titles.clear();
            sent.clear();
        }

        /** True if somebody would see these words anywhere on their screen. */
        public boolean sees(String words) {
            return chat.stream().anyMatch(l -> l.contains(words)) || hotbar.stream().anyMatch(l -> l.contains(words)) || titles.stream().anyMatch(l -> l.contains(words))
                    || bars.stream().anyMatch(b -> plain(b.name()).contains(words));
        }
    }

    public static String plain(Component c) {
        return PlainTextComponentSerializer.plainText().serialize(c);
    }

    private final Map<String, Human> known = new HashMap<>();

    public Human join(String name, double x, double z) {
        Human was = known.get(name);
        Human h = was == null ? new Human(name, UUID.nameUUIDFromBytes(name.getBytes()), Stack.data(), new Bag(null, 41, Component.empty(), InventoryType.PLAYER), new Location(world, x, GROUND, z))
                : new Human(name, was.id, was.entity.getPersistentDataContainer(), was.bag, new Location(world, x, GROUND, z));
        if (was != null) h.health = was.health <= 0 ? 0 : was.health;
        known.put(name, h);
        things.add(h);
        call(new PlayerJoinEvent(h.p, Component.empty()));
        for (Thing t : List.copyOf(things)) if (t instanceof Human o && o != h) {
            h.track(o.p);
            o.track(h.p);
        }
        return h;
    }

    /** Everybody who was ever here. */
    public Collection<Human> everybody() {
        return known.values();
    }

    public Human respawn(Human h, double x, double z) {
        h.health = 20;
        h.put(new Location(world, x, GROUND, z));
        return h;
    }

    // ------------------------------------------------------------------ items and menus

    /** What an item is called. */
    public static String name(ItemStack it) {
        return it == null || !it.hasItemMeta() || it.getItemMeta().displayName() == null ? "" : plain(it.getItemMeta().displayName());
    }

    /** A chest, a menu or a player's pockets. */
    public static final class Bag {
        private static final Map<Object, Bag> ALL = new java.util.WeakHashMap<>();
        final InventoryHolder holder;
        final ItemStack[] slots;
        final Component title;
        final InventoryType type;
        Player owner;
        private Object face;

        Bag(InventoryHolder holder, int size, Component title, InventoryType type) {
            this.holder = holder;
            this.slots = new ItemStack[size];
            this.title = title;
            this.type = type;
        }

        static Bag real(Inventory inv) {
            return ALL.get(inv);
        }

        public ItemStack[] slots() { return slots; }

        public int count(Material m) {
            int n = 0;
            for (ItemStack it : slots) if (it != null && it.getType() == m) n += it.getAmount();
            return n;
        }

        @SuppressWarnings("unchecked")
        <T> T of(Class<T> kind) {
            if (face == null) {
                Map<String, Fake.Does> does = new HashMap<>();
                does.put("getSize", a -> slots.length);
                does.put("getHolder", a -> holder);
                does.put("getType", a -> type);
                does.put("getContents", a -> slots.clone());
                does.put("getItem", a -> slots[a[0] instanceof EquipmentSlot s ? s == EquipmentSlot.OFF_HAND ? 40 : 0 : (Integer) a[0]]);
                does.put("setItem", a -> {
                    slots[a[0] instanceof EquipmentSlot s ? s == EquipmentSlot.OFF_HAND ? 40 : 0 : (Integer) a[0]] = a[1] instanceof ItemStack it && !it.isEmpty() ? it : null;
                    return null;
                });
                does.put("getItemInMainHand", a -> slots[0] == null ? new Stack(Material.AIR, 0) : slots[0]);
                does.put("getItemInOffHand", a -> slots[40] == null ? new Stack(Material.AIR, 0) : slots[40]);
                does.put("addItem", a -> {
                    HashMap<Integer, ItemStack> left = new HashMap<>();
                    ItemStack[] add = (ItemStack[]) a[0];
                    for (int i = 0; i < add.length; i++) {
                        int free = -1;
                        for (int s = Math.min(35, slots.length - 1); s >= 0; s--) if (slots[s] == null) free = s;
                        if (free < 0) left.put(i, add[i]);
                        else slots[free] = add[i];
                    }
                    return left;
                });
                face = type == InventoryType.PLAYER ? Fake.of(PlayerInventory.class, does) : Fake.of(Inventory.class, does);
                ALL.put(face, this);
            }
            return (T) face;
        }
    }

    private static InventoryView view(Human h, Bag top, Bag bottom) {
        Inventory above = top.of(Inventory.class);
        Inventory below = bottom.of(Inventory.class);
        return Fake.of(InventoryView.class, Map.of("getTopInventory", a -> above, "getBottomInventory", a -> below, "getPlayer", a -> h.p, "getType", a -> top.type,
                "convertSlot", a -> (Integer) a[0] < top.slots.length ? (Integer) a[0] : (Integer) a[0] - top.slots.length,
                "getInventory", a -> (Integer) a[0] < 0 ? null : (Integer) a[0] < top.slots.length ? above : below,
                "getItem", a -> (Integer) a[0] >= 0 && (Integer) a[0] < top.slots.length ? top.slots[(Integer) a[0]] : null, "title", a -> top.title));
    }

    /** The menu a player looks at (null = none), and what it is called. */
    public static Bag menu(Human h) {
        Bag b = Bag.real(h.view.getTopInventory());
        return b == null || b.type == InventoryType.CRAFTING ? null : b;
    }

    public static String title(Human h) {
        Bag b = menu(h);
        return b == null ? "" : plain(b.title);
    }

    // ------------------------------------------------------------------ events

    private record Hears(Listener who, Method how, Class<?> what, EventHandler rules) {}

    private final List<Hears> listeners = new ArrayList<>();

    public void listen(Listener l) {
        for (Method m : l.getClass().getMethods()) {
            EventHandler rules = m.getAnnotation(EventHandler.class);
            if (rules == null) continue;
            m.setAccessible(true);
            listeners.add(new Hears(l, m, m.getParameterTypes()[0], rules));
        }
        listeners.sort(Comparator.comparingInt(h -> h.rules().priority().getSlot()));
    }

    /** Everything that listens to events. */
    public java.util.Set<Listener> listeners() {
        return listeners.stream().map(Hears::who).collect(java.util.stream.Collectors.toSet());
    }

    public <E extends Event> E call(E e) {
        for (Hears h : List.copyOf(listeners)) {
            if (!h.what().isInstance(e) || h.rules().ignoreCancelled() && e instanceof Cancellable c && c.isCancelled() || !plugin.isEnabled() && h.who().getClass().getName().startsWith("com.mythicpowers.") && !h.who().getClass().getName().contains("Test")) continue;
            try {
                h.how().invoke(h.who(), e);
            } catch (InvocationTargetException ex) {
                errors.add(ex.getCause());
            } catch (IllegalAccessException ex) {
                errors.add(ex);
            }
        }
        return e;
    }

    // ------------------------------------------------------------------ the server and the plugin

    public MythicPowers plugin;
    public PluginCommand power;
    public final List<String> broadcasts = new ArrayList<>();

    /** Starts the plugin on a new pretend server. home = an empty folder, res = src/main/resources. */
    public MiniServer(Path home, Path res) throws Exception {
        Logger logger = Logger.getAnonymousLogger();
        logger.setUseParentHandlers(false);
        logger.setLevel(Level.ALL);
        logger.addHandler(new Handler() {
            @Override
            public void publish(LogRecord r) {
                log.add(r.getLevel() + " " + r.getMessage());
                if (r.getThrown() != null) errors.add(r.getThrown());
            }

            @Override public void flush() {}
            @Override public void close() {}
        });
        Map<String, Fake.Does> clock = new HashMap<>();
        clock.put("runTask", a -> task((Runnable) a[1], 1, 0));
        clock.put("runTaskAsynchronously", a -> task((Runnable) a[1], 1, 0));
        clock.put("runTaskLater", a -> task((Runnable) a[1], (Long) a[2], 0));
        clock.put("runTaskTimer", a -> task((Runnable) a[1], (Long) a[2], (Long) a[3]));
        clock.put("cancelTask", a -> jobs.removeIf(j -> j.id() == (Integer) a[0]));
        BukkitScheduler scheduler = Fake.of(BukkitScheduler.class, clock);
        PluginManager manager = Fake.of(PluginManager.class, Map.of("registerEvents", a -> {
            listen((Listener) a[0]);
            return null;
        }, "callEvent", a -> call((Event) a[0])));
        UnsafeValues unsafe = Fake.of(UnsafeValues.class, Map.of("createDamageSourceBuilder", a -> {
            Entity[] by = new Entity[1];
            DamageSource.Builder[] me = new DamageSource.Builder[1];
            me[0] = Fake.of(DamageSource.Builder.class, Map.of("withCausingEntity", x -> {
                by[0] = (Entity) x[0];
                return me[0];
            }, "withDirectEntity", x -> me[0], "build", x -> Fake.of(DamageSource.class, Map.of("getCausingEntity", y -> by[0], "getDirectEntity", y -> by[0]))));
            return me[0];
        }));
        Map<String, Fake.Does> does = new HashMap<>();
        does.put("getScheduler", a -> scheduler);
        does.put("getPluginManager", a -> manager);
        does.put("getUnsafe", a -> unsafe);
        does.put("getLogger", a -> logger);
        does.put("isPrimaryThread", a -> true);
        does.put("getCurrentTick", a -> tick);
        does.put("getPort", a -> 25565);
        does.put("getOnlinePlayers", a -> (Collection<Player>) players(null));
        does.put("getPlayer", a -> players(null).stream().filter(p -> p.getUniqueId().equals(a[0]) || p.getName().equals(a[0])).findFirst().orElse(null));
        does.put("getPlayerExact", a -> players(null).stream().filter(p -> p.getName().equalsIgnoreCase((String) a[0])).findFirst().orElse(null));
        does.put("getOfflinePlayer", a -> known.values().stream().filter(h -> h.id.equals(a[0])).map(h -> (OfflinePlayer) h.p).findFirst()
                .orElseGet(() -> Fake.of(OfflinePlayer.class, Map.of("getUniqueId", x -> a[0], "getName", x -> null))));
        does.put("getOfflinePlayerIfCached", a -> known.values().stream().filter(h -> h.name.equalsIgnoreCase((String) a[0])).map(h -> h.p).findFirst().orElse(null));
        does.put("getWorlds", a -> List.of(world, other));
        does.put("getWorld", a -> List.of(world, other).stream().filter(w -> w.getName().equals(a[0]) || w.getUID().equals(a[0])).findFirst().orElse(null));
        does.put("createInventory", a -> new Bag((InventoryHolder) a[0], a[1] instanceof Integer n ? n : 27, a.length > 2 && a[2] instanceof Component c ? c : Component.empty(), InventoryType.CHEST).of(Inventory.class));
        does.put("broadcast", a -> {
            broadcasts.add(plain((Component) a[0]));
            for (Player p : players(null)) p.sendMessage((Component) a[0]);
            return 1;
        });
        does.put("getPluginCommand", a -> a[0].equals("power") ? power : null);
        does.put("getTag", a -> {
            String kind = ((NamespacedKey) a[1]).getKey();
            String end = kind.endsWith("s") ? kind.substring(0, kind.length() - 1) : kind;
            return Fake.of(Tag.class, Map.of("isTagged", x -> ((Material) x[0]).name().toLowerCase().endsWith(kind) || ((Material) x[0]).name().toLowerCase().endsWith(end)));
        });
        Fake.put(Bukkit.class, "server", Fake.of(Server.class, does));

        plugin = new MythicPowers();
        PluginDescriptionFile about;
        try (InputStream in = Files.newInputStream(res.resolve("plugin.yml"))) {
            about = new PluginDescriptionFile(in);
        }
        for (Map.Entry<String, Object> e : Map.of("description", about, "pluginMeta", about, "classLoader", MythicPowers.class.getClassLoader(), "dataFolder", home.toFile(),
                "configFile", new File(home.toFile(), "config.yml"), "logger", logger, "server", Bukkit.getServer(), "isEnabled", true).entrySet()) {
            Fake.put(plugin, e.getKey(), e.getValue());
        }
        var make = PluginCommand.class.getDeclaredConstructor(String.class, Plugin.class);
        make.setAccessible(true);
        power = make.newInstance("power", plugin);
        plugin.onEnable();
    }

    /** /power ... by this player. */
    public void run(Human h, String... args) {
        attempt(() -> power.getExecutor().onCommand(h.p, power, "power", args));
    }

    /** Stops the plugin, like a server that stops or reloads. */
    public void stop() throws Exception {
        Fake.put(plugin, "isEnabled", false);
        attempt(plugin::onDisable);
    }

    /** How many effects (displays) are in the world right now. */
    public long effects() {
        return things.stream().filter(t -> !t.living()).count();
    }

    /** The errors so far, each kind once, with the place in the plugin it comes from. */
    public List<String> problems() {
        Map<String, Integer> all = new LinkedHashMap<>();
        for (Throwable t : errors) {
            String where = Arrays.stream(t.getStackTrace()).filter(s -> s.getClassName().startsWith("com.mythicpowers") && !s.getClassName().startsWith("com.mythicpowers.test")).limit(3)
                    .map(s -> s.getFileName() + ":" + s.getLineNumber()).reduce((x, y) -> x + " < " + y).orElse("?");
            all.merge(t + " at " + where, 1, Integer::sum);
        }
        return all.entrySet().stream().map(e -> e.getValue() + "x " + e.getKey()).toList();
    }
}
