package pl.marcinchwedczuk.mobiviewer.domain.mobi;

import pl.marcinchwedczuk.mobiviewer.domain.help.HelpCatalog;
import pl.marcinchwedczuk.mobiviewer.domain.io.FieldReader;
import pl.marcinchwedczuk.mobiviewer.domain.io.Formats;
import pl.marcinchwedczuk.mobiviewer.domain.io.InvalidFileException;
import pl.marcinchwedczuk.mobiviewer.domain.structure.Field;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

/**
 * Layout of a text record: the (compressed) text followed by trailing entries, as described by
 * the MOBI header's <i>Extra Record Data Flags</i>.
 * <p>
 * In file order: text data, multibyte overlap (flag bit 0), then one entry per set flag bit starting with
 * the highest bit, so the entry for bit 1 (TBS indexing) is at the very end. Entries for bits 1+ end with
 * their own size, a backward-encoded variable-width integer; the multibyte entry ends with a byte whose
 * low 2 bits hold the number of overlap bytes.
 *
 * @param text             the text data, still compressed
 * @param multibyteOverlap bytes completing the last character of this record (a copy of the next record's
 *                         first bytes), without the count byte; empty when there are none
 */
public record TextRecord(ByteBuffer text, ByteBuffer multibyteOverlap, List<Field> fields) {
    private static final HelpCatalog HELP = HelpCatalog.load(TextRecord.class, "TextRecord.help");
    private static final int MULTIBYTE_FLAG = 0x1;

    public TextRecord {
        fields = List.copyOf(fields);
    }

    /**
     * @param file       the whole file
     * @param start      absolute offset of the record
     * @param end        absolute offset where the record ends
     * @param extraFlags <i>Extra Record Data Flags</i> from the MOBI header
     * @param textFormat formats the value of the text data field, e.g. "2,091 bytes, PalmDOC compressed"
     */
    public static TextRecord parse(ByteBuffer file, int start, int end, long extraFlags,
                                   java.util.function.Function<byte[], String> textFormat) throws InvalidFileException {
        // Walk backwards from the end to find the size of every trailing entry.
        record Entry(String name, int size, String help) { }
        List<Entry> entries = new ArrayList<>(); // from the end of the record towards its start
        int textEnd = end;
        for (int bit = 1; bit < 32; bit++) {
            if ((extraFlags & (1L << bit)) == 0) continue;
            int size = backwardVarInt(file, start, textEnd);
            if (size <= 0 || size > textEnd - start) {
                throw new InvalidFileException("Invalid size %d of trailing entry for flag bit %d in record at 0x%08X."
                        .formatted(size, bit, start));
            }
            entries.add(new Entry(entryName(bit), size, entryHelp(bit)));
            textEnd -= size;
        }
        if ((extraFlags & MULTIBYTE_FLAG) != 0) {
            if (textEnd <= start) {
                throw new InvalidFileException("Missing multibyte overlap entry in record at 0x%08X.".formatted(start));
            }
            int size = (file.get(textEnd - 1) & 0x3) + 1;
            if (size > textEnd - start) {
                throw new InvalidFileException("Invalid multibyte overlap size in record at 0x%08X.".formatted(start));
            }
            entries.add(new Entry("Multibyte Overlap", size, HELP.get("Multibyte Overlap")));
            textEnd -= size;
        }

        int overlapCount = entries.stream().anyMatch(e -> e.name().equals("Multibyte Overlap"))
                ? (file.get(textEnd + entries.getLast().size() - 1) & 0x3) : 0;
        var r = new FieldReader(file, start, end, "text record", HELP);
        r.bytes("Text Data", textEnd - start, textFormat);
        for (Entry e : entries.reversed()) {
            r.bytes(e.name(), e.size(), Formats::hexPreview, e.help());
        }
        return new TextRecord(file.slice(start, textEnd - start), file.slice(textEnd, overlapCount), r.fields());
    }

    /** Variable-width integer stored backwards: read from the end, 7 bits per byte, a set high bit marks its first byte. */
    private static int backwardVarInt(ByteBuffer file, int start, int end) {
        int value = 0;
        int shift = 0;
        for (int i = end - 1; i >= start && shift < 28; i--) {
            int b = file.get(i) & 0xFF;
            value |= (b & 0x7F) << shift;
            shift += 7;
            if ((b & 0x80) != 0) break;
        }
        return value;
    }

    private static String entryName(int bit) {
        return switch (bit) {
            case 1 -> "TBS Indexing Data";
            case 2 -> "Uncrossable Breaks";
            default -> "Trailing Entry (bit %d)".formatted(bit);
        };
    }

    private static String entryHelp(int bit) {
        return switch (bit) {
            case 1 -> HELP.get("TBS Indexing Data");
            case 2 -> HELP.get("Uncrossable Breaks");
            default -> HELP.get("Trailing Entry");
        };
    }
}
