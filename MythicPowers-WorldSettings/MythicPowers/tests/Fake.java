package com.mythicpowers.test;

import net.kyori.adventure.text.Component;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Stand-ins for the server's interfaces: what isn't given does nothing and returns nothing. */
public final class Fake {

    private Fake() {}

    public interface Does { Object it(Object[] a) throws Throwable; }

    @SuppressWarnings("unchecked")
    public static <T> T of(Class<T> type, Map<String, Does> does) {
        return (T) Proxy.newProxyInstance(Fake.class.getClassLoader(), new Class<?>[]{type}, (me, m, a) -> {
            Does d = does.get(m.getName());
            if (d != null) return d.it(a == null ? new Object[0] : a);
            Object same = same(me, m, a, type);
            return same == null ? nothing(m) : same;
        });
    }

    /** equals, hashCode and toString of a stand-in (null for any other method). */
    public static Object same(Object me, Method m, Object[] a, Class<?> type) {
        return switch (m.getName()) {
            case "equals" -> a != null && a.length == 1 ? (Object) (me == a[0]) : null;
            case "hashCode" -> a == null ? (Object) System.identityHashCode(me) : null;
            case "toString" -> a == null ? "fake " + type.getSimpleName() : null;
            default -> null;
        };
    }

    /** What a method returns that does nothing. */
    public static Object nothing(Method m) {
        Class<?> r = m.getReturnType();
        if (r == boolean.class) return false;
        if (r == int.class) return 0;
        if (r == long.class) return 0L;
        if (r == double.class) return 0.0;
        if (r == float.class) return 0F;
        if (r == byte.class) return (byte) 0;
        if (r == short.class) return (short) 0;
        if (r == char.class) return (char) 0;
        if (r == String.class) return "";
        if (r == Component.class) return Component.empty();
        if (r == List.class || r == Collection.class) return List.of();
        if (r == Set.class) return Set.of();
        if (r == Map.class) return Map.of();
        return null;
    }

    private static Field field(Object on, String name) throws NoSuchFieldException {
        for (Class<?> c = on instanceof Class<?> k ? k : on.getClass(); c != null; c = c.getSuperclass()) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException ex) {
                // in the class above it, then
            }
        }
        throw new NoSuchFieldException(name);
    }

    public static void put(Object on, String name, Object value) throws Exception {
        field(on, name).set(on instanceof Class<?> ? null : on, value);
    }

    public static Object get(Object on, String name) throws Exception {
        return field(on, name).get(on instanceof Class<?> ? null : on);
    }
}
