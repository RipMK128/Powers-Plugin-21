package com.mythicpowers.power;

import com.mythicpowers.util.Text;

/**
 * An ability and its numbers. Power has them the way they start, PowerManager.spec the way config.yml has them now.
 *
 * @param cooldown     seconds, for an ability that has a cooldown of its own, or -1: the one every power has (2.9.4, PowerManager.
 *                     cooldownSeconds)
 * @param damage       raw HP (2 = one heart) of every hit. It goes straight through armor.
 * @param finaleDamage raw HP of the big blow at its end, or 0
 * @param radius       blocks, or 0 if it has no such number; like range and duration it is explained by its meaning
 * @param duration     ticks, or how many of something there are (Kind.COUNT)
 * @param meaning      what these numbers are, in words
 */
public record AbilitySpec(String name, String description, double cooldown, double damage, double finaleDamage, double radius, double range,
                          int duration, Status status, boolean ultimate, Meaning meaning) {

    /** What an ability's duration is: nothing, how long it lasts, how long it takes until something happens, or how many there are. */
    public enum Kind { NONE, LASTS, AFTER, COUNT }

    /**
     * What an ability's numbers mean (2.10.0: every ability is one of its own, so each explains itself), or null where it has no such number:
     * when it hits, when its last blow falls ("when the ring closes"), and how a sentence goes on after "How" (radius and range), "How long"
     * (LASTS) or "How long until" (AFTER). With COUNT, time is what there are so many of, like "Splinters".
     */
    public record Meaning(String hit, String finale, String radius, String range, String time, Kind kind) {}

    public boolean hasFinale() { return meaning.finale != null; }

    /** True if its duration is ticks (not a number of things, and not nothing). */
    public boolean timed() { return meaning.kind == Kind.LASTS || meaning.kind == Kind.AFTER; }

    /** "How wide the mouth is, from its middle to its teeth, in blocks.", or null. */
    public String radiusHelp() { return meaning.radius == null ? null : "How " + meaning.radius + ", in blocks."; }

    public String rangeHelp() { return meaning.range == null ? null : "How " + meaning.range + ", in blocks."; }

    public String durationHelp() {
        return switch (meaning.kind) {
            case NONE -> null;
            case LASTS -> "How long " + meaning.time + ", in ticks (20 = 1 second).";
            case AFTER -> "How long until " + meaning.time + ", in ticks (20 = 1 second).";
            case COUNT -> meaning.time + ": how many.";
        };
    }

    /** Its duration in a few words, like "3.5s", "after 0.8s" or "7 splinters", or "" if it has none. */
    public String durationShort() {
        return switch (meaning.kind) {
            case NONE -> "";
            case LASTS -> Text.num(duration / 20.0) + "s";
            case AFTER -> "after " + Text.num(duration / 20.0) + "s";
            case COUNT -> duration + " " + Character.toLowerCase(meaning.time.charAt(0)) + meaning.time.substring(1);
        };
    }

    /** An ability while Power writes it down. */
    public static Draft ab(String name, double hearts, String hit, Status status, String description) {
        return new Draft(name, hearts, hit, status, description);
    }

    /** Puts an ability together: only what is said here is in the menus and in config.yml. */
    public static final class Draft {
        private final String name, description, hit;
        private final double hearts;
        private final Status status;
        private String finale, radiusIs, rangeIs, timeIs;
        private double last, radius, range;
        private int duration;
        private Kind kind = Kind.NONE;

        private Draft(String name, double hearts, String hit, Status status, String description) {
            this.name = name;
            this.hearts = hearts;
            this.hit = hit;
            this.status = status;
            this.description = description;
        }

        /** It ends with a blow of its own. when = "when the ring closes". */
        public Draft finale(double hearts, String when) {
            last = hearts;
            finale = when;
            return this;
        }

        /** How big it is, in blocks. is = "wide the ring is": what follows after "How". */
        public Draft size(double blocks, String is) {
            radius = blocks;
            radiusIs = is;
            return this;
        }

        /** How far it goes, in blocks (what follows after "How"). */
        public Draft reach(double blocks, String is) {
            range = blocks;
            rangeIs = is;
            return this;
        }

        /** How many ticks something goes on (what follows after "How long"). */
        public Draft lasts(int ticks, String what) { return time(ticks, what, Kind.LASTS); }

        /** After how many ticks something happens (what follows after "How long until"). */
        public Draft after(int ticks, String what) { return time(ticks, what, Kind.AFTER); }

        /** How many there are, and of what: "Splinters". */
        public Draft count(int many, String what) { return time(many, what, Kind.COUNT); }

        private Draft time(int number, String what, Kind kind) {
            duration = number;
            timeIs = what;
            this.kind = kind;
            return this;
        }

        AbilitySpec done(boolean ultimate) {
            return new AbilitySpec(name, description, -1, hearts * 2, last * 2, radius, range, duration, status, ultimate,
                    new Meaning(hit, finale, radiusIs, rangeIs, timeIs, kind));
        }
    }
}
