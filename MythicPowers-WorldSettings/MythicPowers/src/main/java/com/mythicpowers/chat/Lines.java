package com.mythicpowers.chat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What the powers say (2.3.0): read from the text file src/main/resources/chat/first-words.js in the jar, which explains at
 * the top how it is written. It is one big piece of text inside CHAT(`...`);.
 */
final class Lines {

    /** "meet: one | another": a topic begins at the start of a line, everything indented below it belongs to it too. */
    private static final Pattern TOPIC = Pattern.compile("^([a-z]+):(.*)$");

    /** Section ("common", "ember"...), then topic, then everything written there, in the order of the file. */
    private final Map<String, Map<String, List<String>>> sections = new HashMap<>();

    /**
     * Reads the file.
     *
     * @return false if it isn't one (nothing between two backticks)
     */
    boolean read(String file) {
        int from = file.indexOf('`');
        int to = file.lastIndexOf('`');
        if (from < 0 || to <= from) return false;
        Map<String, List<String>> section = null;
        List<String> topic = null;
        for (String line : file.substring(from + 1, to).split("\\R")) {
            if (line.isBlank() || line.startsWith("#")) continue;
            if (line.startsWith("==")) {
                section = sections.computeIfAbsent(line.substring(2).trim().toLowerCase(Locale.ROOT), k -> new LinkedHashMap<>());
                topic = null;
                continue;
            }
            String text = line;
            if (!Character.isWhitespace(line.charAt(0))) {
                Matcher m = TOPIC.matcher(line);
                if (section == null || !m.matches()) {
                    topic = null;
                    continue;
                }
                topic = section.computeIfAbsent(m.group(1), k -> new ArrayList<>());
                text = m.group(2);
            }
            if (topic == null) continue;
            for (String entry : text.trim().split(" \\| ")) {
                if (!entry.isBlank()) topic.add(entry.trim());
            }
        }
        return true;
    }

    /** Everything written about a topic in one section (nothing: an empty list). */
    List<String> get(String section, String topic) {
        return sections.getOrDefault(section, Map.of()).getOrDefault(topic, List.of());
    }
}
