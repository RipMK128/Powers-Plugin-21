package com.mythicpowers.test;

import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import io.papermc.paper.registry.TypedKey;
import net.kyori.adventure.key.Key;
import org.bukkit.Color;
import org.bukkit.Keyed;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.BlockType;
import org.bukkit.damage.DamageType;
import org.bukkit.inventory.ItemType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.potion.PotionEffectTypeCategory;

import java.util.Collections;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Stand-ins for what a real server has lists of: sounds, effects, items, blocks... */
public final class FakeRegistries implements RegistryAccess {

    private static final Map<String, Class<?>> KINDS = Map.of("sound_event", Sound.class, "attribute", Attribute.class, "mob_effect", PotionEffectType.class,
            "item", ItemType.class, "block", BlockType.class, "damage_type", DamageType.class);
    private static final Map<Object, Registry<?>> MADE = new HashMap<>();

    private static NamespacedKey key(Object o) {
        Key k = o instanceof Key x ? x : o instanceof TypedKey<?> t ? t.key() : Key.key(String.valueOf(o));
        return new NamespacedKey(k.namespace(), k.value());
    }

    private static Object entry(Class<?> type, NamespacedKey n) {
        if (type == PotionEffectType.class) return new Effect(n);
        if (type == null || !type.isInterface()) return null;
        Map<String, Fake.Does> does = new HashMap<>(Map.of("getKey", x -> n, "key", x -> n, "name", x -> n.getKey(), "toString", x -> n.toString()));
        if (type == ItemType.class) {
            Material m = Material.getMaterial(n.getKey().toUpperCase(Locale.ROOT));
            does.put("createItemStack", x -> new Stack(m, x.length > 0 && x[0] instanceof Integer i ? i : 1));
            does.put("getMaxStackSize", x -> 64);
        }
        if (type == BlockType.class) {
            does.put("isInteractable", x -> n.getKey().matches(".*(chest|barrel|shulker|door|gate|button|lever|crafting|anvil|furnace|stairs|fence|bed|table).*"));
            does.put("isSolid", x -> !n.getKey().contains("air"));
        }
        return Fake.of(type, does);
    }

    private static Registry<?> make(Class<?> type) {
        Map<String, Object> made = new HashMap<>();
        Fake.Does one = a -> {
            NamespacedKey n = key(a[0]);
            Object old = made.get(n.toString());
            if (old == null && (old = entry(type, n)) != null) made.put(n.toString(), old);
            return old;
        };
        return Fake.of(Registry.class, Map.of("get", one, "getOrThrow", one, "iterator", a -> Collections.emptyIterator()));
    }

    @Override
    @SuppressWarnings({"unchecked", "removal"})
    public <T extends Keyed> Registry<T> getRegistry(Class<T> c) {
        return (Registry<T>) MADE.computeIfAbsent(c, k -> make(c));
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T extends Keyed> Registry<T> getRegistry(RegistryKey<T> k) {
        Class<?> kind = KINDS.get(k.key().value());
        return (Registry<T>) MADE.computeIfAbsent(kind == null ? k.key().value() : kind, x -> make(kind));
    }

    @SuppressWarnings({"deprecation", "removal"})
    private static final class Effect extends PotionEffectType {
        private final NamespacedKey key;

        Effect(NamespacedKey key) { this.key = key; }

        @Override public PotionEffect createEffect(int duration, int amplifier) { return null; }
        @Override public boolean isInstant() { return false; }
        @Override public PotionEffectTypeCategory getCategory() { return null; }
        @Override public Color getColor() { return null; }
        @Override public double getDurationModifier() { return 0; }
        @Override public int getId() { return 0; }
        @Override public String getName() { return key.getKey().toUpperCase(Locale.ROOT); }
        @Override public Map<Attribute, AttributeModifier> getEffectAttributes() { return Map.of(); }
        @Override public double getAttributeModifierAmount(Attribute attribute, int amplifier) { return 0; }
        @Override public PotionEffectType.Category getEffectCategory() { return null; }
        @Override public NamespacedKey getKey() { return key; }
        @Override public String translationKey() { return "effect." + key.getKey(); }
        @Override public String getTranslationKey() { return translationKey(); }
    }
}
