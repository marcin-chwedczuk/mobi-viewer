package pl.marcinchwedczuk.mobiviewer.domain.mobi;

import java.util.Map;

/**
 * MOBI language codes are Windows LCIDs: the low byte is the primary language,
 * bits 10-15 the sub-language (dialect).
 */
final class Languages {
    private static final Map<Integer, String> PRIMARY = Map.ofEntries(
            Map.entry(0x00, "neutral"), Map.entry(0x01, "Arabic"), Map.entry(0x02, "Bulgarian"),
            Map.entry(0x03, "Catalan"), Map.entry(0x04, "Chinese"), Map.entry(0x05, "Czech"),
            Map.entry(0x06, "Danish"), Map.entry(0x07, "German"), Map.entry(0x08, "Greek"),
            Map.entry(0x09, "English"), Map.entry(0x0A, "Spanish"), Map.entry(0x0B, "Finnish"),
            Map.entry(0x0C, "French"), Map.entry(0x0D, "Hebrew"), Map.entry(0x0E, "Hungarian"),
            Map.entry(0x0F, "Icelandic"), Map.entry(0x10, "Italian"), Map.entry(0x11, "Japanese"),
            Map.entry(0x12, "Korean"), Map.entry(0x13, "Dutch"), Map.entry(0x14, "Norwegian"),
            Map.entry(0x15, "Polish"), Map.entry(0x16, "Portuguese"), Map.entry(0x18, "Romanian"),
            Map.entry(0x19, "Russian"), Map.entry(0x1A, "Croatian / Serbian"), Map.entry(0x1B, "Slovak"),
            Map.entry(0x1D, "Swedish"), Map.entry(0x1E, "Thai"), Map.entry(0x1F, "Turkish"),
            Map.entry(0x22, "Ukrainian"), Map.entry(0x24, "Slovenian"), Map.entry(0x25, "Estonian"),
            Map.entry(0x26, "Latvian"), Map.entry(0x27, "Lithuanian"));

    private Languages() { }

    /** E.g. {@code 0x00000415 (Polish)} or {@code 0x00000809 (English, dialect 2)}. */
    static String describe(long code) {
        String hex = "0x%08X".formatted(code);
        if (code == 0) return hex + " (not set)";
        String language = PRIMARY.getOrDefault((int) (code & 0xFF), "unknown");
        long dialect = (code >> 10) & 0x3F;
        return hex + " (" + language + (dialect > 1 ? ", dialect " + dialect : "") + ")";
    }
}
