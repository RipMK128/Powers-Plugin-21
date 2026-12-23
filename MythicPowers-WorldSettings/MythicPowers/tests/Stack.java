package com.mythicpowers.test;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.FireworkEffectMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataContainer;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;

/** An item of the pretend server (MiniServer). */
public final class Stack extends ItemStack {

    private final Material type;
    private int amount;
    private Map<String, Object> meta;

    public Stack(Material type, int amount) {
        this.type = type;
        this.amount = amount;
    }

    @Override public Material getType() { return amount <= 0 ? Material.AIR : type; }
    @Override public int getAmount() { return amount; }
    @Override public void setAmount(int amount) { this.amount = amount; }
    @Override public int getMaxStackSize() { return 64; }
    @Override public boolean isEmpty() { return amount <= 0 || type == Material.AIR; }
    @Override public boolean hasItemMeta() { return meta != null; }
    @Override public ItemMeta getItemMeta() { return meta(meta == null ? new HashMap<>() : new HashMap<>(meta), type); }
    @Override public boolean isSimilar(ItemStack o) { return o != null && o.getType() == type; }
    @Override public boolean equals(Object o) { return o instanceof ItemStack i && i.getType() == getType() && i.getAmount() == amount; }
    @Override public int hashCode() { return type.hashCode() + amount; }
    @Override public String toString() { return amount + " " + type; }

    @Override
    @SuppressWarnings("unchecked")
    public boolean setItemMeta(ItemMeta m) {
        meta = m == null ? null : new HashMap<>((Map<String, Object>) ((Holds) m).all());
        return true;
    }

    @Override
    public ItemStack clone() {
        Stack s = new Stack(type, amount);
        s.meta = meta == null ? null : new HashMap<>(meta);
        return s;
    }


    /** What a pretend item holds. */
    public interface Holds { Map<String, Object> all(); }

    private static ItemMeta meta(Map<String, Object> all, Material type) {
        Class<?> kind = type == Material.PLAYER_HEAD ? SkullMeta.class : type == Material.FIREWORK_STAR ? FireworkEffectMeta.class : ItemMeta.class;
        return (ItemMeta) Proxy.newProxyInstance(Stack.class.getClassLoader(), new Class<?>[]{kind, Holds.class}, (me, m, a) -> {
            String n = m.getName();
            int count = a == null ? 0 : a.length;
            if (n.equals("all")) return all;
            if (n.equals("getPersistentDataContainer")) return all.computeIfAbsent("data", k -> data());
            if (n.equals("displayName") || n.equals("lore")) {
                if (count == 0) return all.get(n);
                all.put(n, a[0]);
                return null;
            }
            if (n.startsWith("set") && count == 1) {
                all.put(n.substring(3), a[0]);
                return m.getReturnType() == boolean.class ? true : null;
            }
            if (n.startsWith("has") && count == 0) return all.get(n.substring(3)) != null;
            if (n.startsWith("get") && count == 0 && all.containsKey(n.substring(3))) return all.get(n.substring(3));
            Object same = Fake.same(me, m, a, ItemMeta.class);
            return same != null ? same : Fake.nothing(m);
        });
    }

    public static PersistentDataContainer data() {
        Map<Object, Object> all = new HashMap<>();
        return Fake.of(PersistentDataContainer.class, Map.of("get", a -> all.get(a[0]), "has", a -> all.containsKey(a[0]), "set", a -> all.put(a[0], a[2]),
                "remove", a -> all.remove(a[0]), "getOrDefault", a -> all.getOrDefault(a[0], a[2])));
    }
}
