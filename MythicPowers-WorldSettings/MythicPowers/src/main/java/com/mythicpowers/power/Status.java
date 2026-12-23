package com.mythicpowers.power;

/** Extra effect an ability applies to whatever it hits. */
public enum Status {
    NONE("None"),
    SLOW("Slowness"),
    ROOT("Root"),
    BLIND("Blindness"),
    DARKNESS("Darkness"),
    WITHER("Withering"),
    POISON("Poison"),
    BURN("Burning"),
    FREEZE("Frostbite"),
    LEVITATE("Levitation"),
    WEAKNESS("Weakness"),
    NAUSEA("Nausea"),
    KNOCKUP("Knock-up"),
    PULL("Pull"),
    /** How much it heals is effects.lifesteal-percent, so the menus add the number themselves. */
    LIFESTEAL("Lifesteal"),
    GLOW("Revealed"),
    SILENCE("Silence (blocks powers)"),
    RANDOM("Random curse");

    private final String label;

    Status(String label) { this.label = label; }

    public String label() { return label; }

    /**
     * True for an effect that is nothing but a Minecraft potion effect (Slowness, Blindness, Wither...): it does nothing
     * while effects.potion-effects is off (the default since 1.35.0). Burning, Frostbite, Knock-up, Pull, Lifesteal and
     * Silence need no potion effect, and Levitation lifts them up instead.
     */
    public boolean potionOnly() {
        return switch (this) {
            case SLOW, ROOT, BLIND, DARKNESS, WITHER, POISON, WEAKNESS, NAUSEA, GLOW -> true;
            default -> false;
        };
    }
}
