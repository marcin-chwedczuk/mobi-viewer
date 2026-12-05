package pl.marcinchwedczuk.mobiviewer.domain.help;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Field descriptions loaded from a {@code .help} resource file:
 * <pre>
 * Optional comment lines before the first entry are ignored.
 * ## Field Name
 * &lt;p&gt;Mini HTML description...&lt;/p&gt;
 * </pre>
 */
public final class HelpCatalog {
    private final Map<String, String> entries;

    private HelpCatalog(Map<String, String> entries) {
        this.entries = Collections.unmodifiableMap(new LinkedHashMap<>(entries)); // keeps file order
    }

    /** Loads {@code resourceName} located next to {@code anchor} class. */
    public static HelpCatalog load(Class<?> anchor, String resourceName) {
        try (InputStream in = anchor.getResourceAsStream(resourceName)) {
            if (in == null) {
                throw new IllegalStateException("Missing help resource %s next to %s.".formatted(resourceName, anchor));
            }
            return parse(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static HelpCatalog parse(String text) {
        Map<String, String> entries = new LinkedHashMap<>();
        String key = null;
        StringBuilder body = new StringBuilder();
        for (String line : text.split("\\R", -1)) {
            if (line.startsWith("## ")) {
                if (key != null) put(entries, key, body);
                key = line.substring(3).trim();
                body.setLength(0);
            } else if (key != null) {
                body.append(line).append('\n');
            }
        }
        if (key != null) put(entries, key, body);
        return new HelpCatalog(entries);
    }

    private static void put(Map<String, String> entries, String key, StringBuilder body) {
        if (entries.putIfAbsent(key, body.toString().strip()) != null) {
            throw new IllegalArgumentException("Duplicate help entry: " + key);
        }
    }

    /** @return the description, or an empty string when there is none */
    public String get(String fieldName) {
        return entries.getOrDefault(fieldName, "");
    }

    public Set<String> fieldNames() {
        return entries.keySet();
    }
}
