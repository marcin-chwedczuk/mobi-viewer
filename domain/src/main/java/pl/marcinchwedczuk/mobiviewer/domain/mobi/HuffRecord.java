package pl.marcinchwedczuk.mobiviewer.domain.mobi;

import pl.marcinchwedczuk.mobiviewer.domain.help.HelpCatalog;
import pl.marcinchwedczuk.mobiviewer.domain.io.FieldReader;
import pl.marcinchwedczuk.mobiviewer.domain.io.Formats;
import pl.marcinchwedczuk.mobiviewer.domain.io.InvalidFileException;
import pl.marcinchwedczuk.mobiviewer.domain.structure.Field;
import pl.marcinchwedczuk.mobiviewer.domain.structure.TableContent;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;

/**
 * HUFF record: the Huffman code tables of HUFF/CDIC compression.
 * <p>
 * The cache table is indexed by the next 8 bits of input: each entry gives the code length, whether
 * the length is final ("terminal") and the maximum code. For longer codes the base table gives the
 * minimum and maximum code of each code length (1-32). Both tables are stored twice, big-endian and little-endian.
 */
public record HuffRecord(long[] cacheEntries, long[] baseEntries, List<Field> fields) {
    static final int HEADER_SIZE = 24;
    static final int CACHE_ENTRIES = 256;
    static final int BASE_ENTRIES = 64;

    private static final HelpCatalog HELP = HelpCatalog.load(HuffRecord.class, "Huff.help");

    public static HuffRecord parse(ByteBuffer file, int start, int end) throws InvalidFileException {
        var r = new FieldReader(file, start, end, "HUFF record", HELP);
        byte[] magic = r.bytes("Identifier", 4, Formats::fourCC);
        if (!new String(magic, java.nio.charset.StandardCharsets.ISO_8859_1).equals("HUFF")) {
            throw new InvalidFileException("Not a HUFF record at offset 0x%08X.".formatted(start));
        }
        long headerLength = r.u32("Header Length", n -> Formats.decimal(n) + " bytes");
        long cacheOffset = r.u32("Cache Table Offset", Formats::decimal);
        long baseOffset = r.u32("Base Table Offset", Formats::decimal);
        long cacheLeOffset = r.u32("Cache Table Offset (LE)", Formats::decimal);
        long baseLeOffset = r.u32("Base Table Offset (LE)", Formats::decimal);
        if (headerLength != HEADER_SIZE) {
            throw new InvalidFileException("Unsupported HUFF header length %d.".formatted(headerLength));
        }

        // Tables in file order; usually exactly in this order without gaps.
        record Table(String name, long offset, int entries, ByteOrder order) { }
        List<Table> tables = new ArrayList<>(List.of(
                new Table("Cache Table", cacheOffset, CACHE_ENTRIES, ByteOrder.BIG_ENDIAN),
                new Table("Base Table", baseOffset, BASE_ENTRIES, ByteOrder.BIG_ENDIAN),
                new Table("Cache Table (LE)", cacheLeOffset, CACHE_ENTRIES, ByteOrder.LITTLE_ENDIAN),
                new Table("Base Table (LE)", baseLeOffset, BASE_ENTRIES, ByteOrder.LITTLE_ENDIAN)));
        tables.sort(java.util.Comparator.comparingLong(Table::offset));

        long[] cache = null, base = null;
        for (Table t : tables) {
            long absolute = start + t.offset();
            if (absolute < r.position() || absolute + 4L * t.entries() > end) {
                throw new InvalidFileException("HUFF %s at offset %d is outside of the record or overlaps another table."
                        .formatted(t.name(), t.offset()));
            }
            if (absolute > r.position()) r.bytes("Unknown", (int) (absolute - r.position()), Formats::unknownBytes);
            byte[] bytes = r.bytes(t.name(), 4 * t.entries(), b -> "%d entries".formatted(t.entries()));
            long[] values = readTable(bytes, t.order());
            if (t.name().equals("Cache Table")) cache = values;
            if (t.name().equals("Base Table")) base = values;
        }
        if (r.remaining() > 0) r.bytes("Unknown", r.remaining(), Formats::unknownBytes);
        return new HuffRecord(cache, base, r.fields());
    }

    private static long[] readTable(byte[] bytes, ByteOrder order) {
        ByteBuffer buf = ByteBuffer.wrap(bytes).order(order);
        long[] values = new long[bytes.length / 4];
        for (int i = 0; i < values.length; i++) values[i] = Integer.toUnsignedLong(buf.getInt(4 * i));
        return values;
    }

    /** Cache table entry: bits 0-4 code length, bit 7 terminal flag, bits 8-31 maximum code. */
    public TableContent cacheTable() {
        List<List<String>> rows = new ArrayList<>();
        for (int i = 0; i < cacheEntries.length; i++) {
            long v = cacheEntries[i];
            rows.add(List.of("0x%02X".formatted(i), "%8s".formatted(Integer.toBinaryString(i)).replace(' ', '0'),
                    Long.toString(v & 0x1F), (v & 0x80) != 0 ? "yes" : "no", "0x%06X".formatted(v >>> 8)));
        }
        return new TableContent(List.of("Index", "Next 8 Bits", "Code Length", "Terminal", "Max Code"), rows);
    }

    /** Base table: pairs of (minimum code, maximum code) for code lengths 1-32. */
    public TableContent baseTable() {
        List<List<String>> rows = new ArrayList<>();
        for (int len = 1; len <= BASE_ENTRIES / 2; len++) {
            rows.add(List.of(Integer.toString(len),
                    Formats.hex32(baseEntries[2 * (len - 1)]), Formats.hex32(baseEntries[2 * (len - 1) + 1])));
        }
        return new TableContent(List.of("Code Length", "Min Code", "Max Code"), rows);
    }
}
