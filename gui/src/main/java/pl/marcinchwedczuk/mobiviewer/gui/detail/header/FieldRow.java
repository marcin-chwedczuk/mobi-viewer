package pl.marcinchwedczuk.mobiviewer.gui.detail.header;

import pl.marcinchwedczuk.mobiviewer.domain.structure.Field;

import java.util.HexFormat;
import java.util.OptionalInt;

/**
 * A header field formatted for display in the four-column fields table.
 */
public record FieldRow(String offset, String name, String value, String raw, String helpHtml, OptionalInt target,
                       java.nio.ByteBuffer rawBytes) {
    /** Copying a raw value copies at most this many bytes. */
    static final int MAX_COPIED_BYTES = 1 << 20;

    /** All raw bytes of the field in hex (up to {@link #MAX_COPIED_BYTES}). */
    public String fullRaw() {
        byte[] bytes = new byte[Math.min(rawBytes.remaining(), MAX_COPIED_BYTES)];
        rawBytes.get(rawBytes.position(), bytes);
        return HEX.formatHex(bytes) + (rawBytes.remaining() > MAX_COPIED_BYTES ? " …" : "");
    }

    /** Longer raw values are truncated, the full bytes are available in the hex view. */
    static final int MAX_RAW_BYTES = 16;

    private static final HexFormat HEX = HexFormat.ofDelimiter(" ").withUpperCase();

    public static FieldRow of(Field field) {
        byte[] raw = new byte[Math.min(field.size(), MAX_RAW_BYTES)];
        field.raw().get(0, raw);
        String rawText = HEX.formatHex(raw) + (field.size() > MAX_RAW_BYTES ? " …" : "");

        return new FieldRow(
                "%08X".formatted(field.offset()),
                field.name(),
                field.value(),
                rawText,
                field.helpHtml(),
                field.targetRecord(),
                field.raw());
    }
}
