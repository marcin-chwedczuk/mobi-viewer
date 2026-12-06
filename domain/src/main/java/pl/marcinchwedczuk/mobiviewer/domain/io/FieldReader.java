package pl.marcinchwedczuk.mobiviewer.domain.io;

import pl.marcinchwedczuk.mobiviewer.domain.help.HelpCatalog;
import pl.marcinchwedczuk.mobiviewer.domain.structure.Field;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.IntFunction;
import java.util.function.LongFunction;

/**
 * Reads consecutive big-endian header fields and records each one as a {@link Field}
 * (absolute offset, raw bytes, formatted value and help text looked up by field name).
 * Declaring and reading a field is a single step, so the displayed fields always match the parser.
 */
public final class FieldReader {
    private final ByteBuffer file;
    private final String structureName;
    private final HelpCatalog help;
    private final List<Field> fields = new ArrayList<>();
    private int position;
    private int limit;

    /**
     * @param file          the whole file; absolute offsets are relative to its position 0
     * @param start         absolute offset of the first field
     * @param structureName used in error messages, e.g. "PalmDB header"
     */
    public FieldReader(ByteBuffer file, int start, String structureName, HelpCatalog help) {
        this(file, start, file.limit(), structureName, help);
    }

    /** @param limit absolute offset where the structure ends; fields may not cross it */
    public FieldReader(ByteBuffer file, int start, int limit, String structureName, HelpCatalog help) {
        this.file = file.duplicate().order(ByteOrder.BIG_ENDIAN);
        this.position = start;
        this.structureName = structureName;
        this.help = help;
        limit(limit);
    }

    /** Changes where the structure ends, e.g. after reading its length field. Capped at the end of file. */
    public void limit(int newLimit) {
        this.limit = Math.min(newLimit, file.limit());
    }

    /** Bytes left before the limit. */
    public int remaining() {
        return Math.max(0, limit - position);
    }

    public int u8(String name, IntFunction<String> format) throws InvalidFileException {
        int start = advance(name, 1);
        int value = Byte.toUnsignedInt(file.get(start));
        add(name, start, format.apply(value));
        return value;
    }

    public int u16(String name, IntFunction<String> format) throws InvalidFileException {
        int start = advance(name, 2);
        int value = Short.toUnsignedInt(file.getShort(start));
        add(name, start, format.apply(value));
        return value;
    }

    public long u32(String name, LongFunction<String> format) throws InvalidFileException {
        int start = advance(name, 4);
        long value = Integer.toUnsignedLong(file.getInt(start));
        add(name, start, format.apply(value));
        return value;
    }

    public byte[] bytes(String name, int length, Function<byte[], String> format) throws InvalidFileException {
        int start = advance(name, length);
        byte[] value = new byte[length];
        file.get(start, value);
        add(name, start, format.apply(value));
        return value;
    }

    /** Like {@link #bytes(String, int, Function)}, but with help text given explicitly instead of looked up by name. */
    public byte[] bytes(String name, int length, Function<byte[], String> format, String helpHtml)
            throws InvalidFileException {
        int start = advance(name, length);
        byte[] value = new byte[length];
        file.get(start, value);
        fields.add(new Field(name, start, file.slice(start, length), format.apply(value), helpHtml));
        return value;
    }

    /** Copies the bytes at the current position into {@code dst} without reading a field. */
    public void peek(byte[] dst) throws InvalidFileException {
        if ((long) position + dst.length > limit) {
            throw new InvalidFileException("Unexpected end of %s at offset 0x%08X.".formatted(structureName, position));
        }
        file.get(position, dst);
    }

    /** Absolute offset of the next field. */
    public int position() {
        return position;
    }

    public List<Field> fields() {
        return List.copyOf(fields);
    }

    private int advance(String name, int size) throws InvalidFileException {
        if (position < 0 || (long) position + size > limit) {
            throw new InvalidFileException("Unexpected end of %s while reading field \"%s\" at offset 0x%08X."
                    .formatted(structureName, name, position));
        }
        int start = position;
        position += size;
        return start;
    }

    private void add(String name, int start, String formatted) {
        fields.add(new Field(name, start, file.slice(start, position - start), formatted, help.get(name)));
    }
}
