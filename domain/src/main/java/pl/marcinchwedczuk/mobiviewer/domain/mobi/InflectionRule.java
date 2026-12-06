package pl.marcinchwedczuk.mobiviewer.domain.mobi;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Inflection rules of dictionaries: small programs, stored as names of inflection index entries, that turn
 * a headword into an inflected form. They work on the UTF-8 bytes of the word:
 * <ul>
 *     <li>{@code 01} insert at the start, {@code 02} insert at the end,
 *         {@code 03} delete at the end, {@code 04} delete at the start;</li>
 *     <li>{@code 0A}–{@code 13} move the cursor back 0–9 bytes from the end;</li>
 *     <li>other bytes ({@code 14} and above) are inserted or deleted.</li>
 * </ul>
 * At the end, bytes are inserted in front of the previous one and deleted backwards, so they are stored
 * in reverse. Follows KindleUnpack's {@code applyInflectionRule}.
 */
final class InflectionRule {
    private static final int INSERT_START = 1, INSERT_END = 2, DELETE_END = 3, DELETE_START = 4;

    private InflectionRule() { }

    /** The inflected form, or empty when the rule cannot be applied (a deleted byte does not match). */
    static Optional<String> apply(String word, byte[] rule) {
        List<Byte> bytes = new ArrayList<>();
        for (byte b : word.getBytes(StandardCharsets.UTF_8)) bytes.add(b);
        int mode = -1;
        int position = bytes.size();
        for (byte r : rule) {
            int b = r & 0xFF;
            if (b >= 0x0A && b <= 0x13) {
                if (mode != INSERT_END && mode != DELETE_END) {
                    mode = INSERT_END;
                    position = bytes.size();
                }
                position -= b - 0x0A;
                if (position < 0) return Optional.empty();
            } else if (b > 0x13) {
                switch (mode) {
                    case INSERT_START -> bytes.add(position++, r);
                    case INSERT_END -> bytes.add(position, r);
                    case DELETE_END -> {
                        if (position <= 0 || bytes.remove(--position) != r) return Optional.empty();
                    }
                    case DELETE_START -> {
                        if (position >= bytes.size() || bytes.remove(position) != r) return Optional.empty();
                    }
                    default -> { return Optional.empty(); }
                }
            } else if (b == INSERT_START || b == DELETE_START) {
                if (mode != INSERT_START && mode != DELETE_START) position = 0;
                mode = b;
            } else if (b == INSERT_END || b == DELETE_END) {
                if (mode != INSERT_END && mode != DELETE_END) position = bytes.size();
                mode = b;
            } else {
                return Optional.empty();
            }
        }
        byte[] out = new byte[bytes.size()];
        for (int i = 0; i < out.length; i++) out[i] = bytes.get(i);
        return Optional.of(new String(out, StandardCharsets.UTF_8));
    }

    /**
     * E.g. {@code end: insert "at", delete "eten"} for a rule that turns "planeten" into "planat".
     * Rules with unknown bytes are shown in hex.
     */
    static String describe(byte[] rule) {
        if (rule.length == 0) return "(no change)";
        var parts = new ArrayList<String>();
        String place = "";
        int mode = -1;
        var run = new ByteArrayOutputStream();
        for (byte r : rule) {
            int b = r & 0xFF;
            if (b > 0x13) {
                if (mode == -1) return hex(rule);
                run.write(b);
                continue;
            }
            flush(parts, mode, run);
            String newPlace;
            if (b >= 0x0A) {
                newPlace = "end";
                if (mode != INSERT_END && mode != DELETE_END) mode = INSERT_END;
                if (!place.equals(newPlace)) parts.add("end:");
                String last = parts.getLast();
                if (last.startsWith("back ")) {
                    parts.set(parts.size() - 1, "back " + (Integer.parseInt(last.substring(5)) + b - 0x0A));
                } else {
                    parts.add("back " + (b - 0x0A));
                }
            } else if (b >= INSERT_START && b <= DELETE_START) {
                newPlace = b == INSERT_START || b == DELETE_START ? "start" : "end";
                if (!place.equals(newPlace)) parts.add(newPlace + ":");
                mode = b;
            } else {
                return hex(rule);
            }
            place = newPlace;
        }
        flush(parts, mode, run);
        // "end:" and "start:" introduce the operations that follow them.
        var text = new StringBuilder();
        for (String part : parts) {
            if (!text.isEmpty()) text.append(part.endsWith(":") ? "; " : text.charAt(text.length() - 1) == ':' ? " " : ", ");
            text.append(part);
        }
        return text.toString();
    }

    private static void flush(List<String> parts, int mode, ByteArrayOutputStream run) {
        if (run.size() == 0) return;
        byte[] bytes = run.toByteArray();
        run.reset();
        boolean reversed = mode == INSERT_END || mode == DELETE_END;
        if (reversed) {
            for (int i = 0, j = bytes.length - 1; i < j; i++, j--) {
                byte t = bytes[i];
                bytes[i] = bytes[j];
                bytes[j] = t;
            }
        }
        String text = new String(bytes, StandardCharsets.UTF_8);
        parts.add((mode == INSERT_START || mode == INSERT_END ? "insert " : "delete ") + "\"" + text + "\"");
    }

    private static String hex(byte[] rule) {
        var text = new StringBuilder("rule");
        for (byte b : rule) text.append(' ').append("%02X".formatted(b & 0xFF));
        return text.toString();
    }
}
