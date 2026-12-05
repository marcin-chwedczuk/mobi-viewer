package pl.marcinchwedczuk.mobiviewer.domain.io;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

/** Formatting helpers for field values. */
public final class Formats {
    public static final Charset CP1252 = Charset.forName("windows-1252");

    private static final DateTimeFormatter DATE_TIME =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss 'UTC'").withZone(ZoneOffset.UTC);
    /** 1904-01-01T00:00:00Z, the Palm OS epoch. */
    private static final long PALM_EPOCH_OFFSET = -2_082_844_800L;

    private Formats() { }

    public static String decimal(long value) {
        return "%,d".formatted(value);
    }

    public static String hex8(long value) { return "0x%02X".formatted(value); }
    public static String hex16(long value) { return "0x%04X".formatted(value); }
    public static String hex32(long value) { return "0x%08X".formatted(value); }

    /** Zero terminated string padded with zeros, e.g. PalmDB name. */
    public static String zeroTerminated(byte[] bytes, Charset charset) {
        int end = 0;
        while (end < bytes.length && bytes[end] != 0) end++;
        return new String(bytes, 0, end, charset);
    }

    public static String quoted(String s) {
        StringBuilder sb = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            if (c < 0x20 || c == 0x7F) sb.append("\\x%02X".formatted((int) c));
            else sb.append(c);
        }
        return sb.append('"').toString();
    }

    /** Four character code, e.g. PalmDB type or a record magic. Non-printable bytes are escaped. */
    public static String fourCC(byte[] bytes) {
        return quoted(new String(bytes, StandardCharsets.ISO_8859_1));
    }

    /**
     * PalmDB timestamps: seconds since 1904-01-01 (Palm OS) when the highest bit is set,
     * otherwise seconds since 1970-01-01 (Unix), which is what calibre and KindleGen write.
     */
    public static String palmDate(long seconds) {
        if (seconds == 0) return "0 (not set)";
        if ((seconds & 0x8000_0000L) != 0) {
            return DATE_TIME.format(Instant.ofEpochSecond(PALM_EPOCH_OFFSET + seconds)) + " (Palm OS epoch)";
        }
        return DATE_TIME.format(Instant.ofEpochSecond(seconds)) + " (Unix epoch)";
    }

    /** Record numbers use {@code 0xFFFFFFFF} for "no such record". */
    public static String recordIndex(long value) {
        return value == 0xFFFF_FFFFL ? "none (0xFFFFFFFF)" : Long.toString(value);
    }

    /** E.g. {@code 2 (PalmDOC)}; unknown values are shown as {@code 7 (unknown)}. */
    public static String named(long value, java.util.Map<Long, String> names) {
        String name = names.get(value);
        return value + " (" + (name != null ? name : "unknown") + ")";
    }

    /** Short description of bytes with unknown meaning. */
    public static String unknownBytes(byte[] bytes) {
        boolean zero = true, ff = true;
        for (byte b : bytes) {
            zero &= b == 0;
            ff &= b == (byte) 0xFF;
        }
        if (bytes.length > 0 && zero) return "%d bytes, all 0x00".formatted(bytes.length);
        if (bytes.length > 0 && ff) return "%d bytes, all 0xFF".formatted(bytes.length);
        return "%d bytes".formatted(bytes.length);
    }

    /** E.g. {@code 0x000A (Read only, Backup)}. */
    public static String flags16(int value, String... names) {
        return flags(value, hex16(value), names);
    }

    public static String flags32(long value, String... names) {
        return flags(value, hex32(value), names);
    }

    private static String flags(long value, String formattedValue, String... names) {
        StringBuilder sb = new StringBuilder();
        long unknown = value;
        for (int bit = 0; bit < names.length; bit++) {
            if ((value & (1L << bit)) != 0 && names[bit] != null) {
                if (!sb.isEmpty()) sb.append(", ");
                sb.append(names[bit]);
                unknown &= ~(1L << bit);
            }
        }
        if (unknown != 0) {
            if (!sb.isEmpty()) sb.append(", ");
            sb.append("unknown ").append(formattedValue.length() == 6 ? hex16(unknown) : hex32(unknown));
        }
        return formattedValue + (sb.isEmpty() ? "" : " (" + sb + ")");
    }
}
