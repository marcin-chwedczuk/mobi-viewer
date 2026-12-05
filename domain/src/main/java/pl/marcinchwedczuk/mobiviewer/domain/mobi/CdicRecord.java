package pl.marcinchwedczuk.mobiviewer.domain.mobi;

import pl.marcinchwedczuk.mobiviewer.domain.help.HelpCatalog;
import pl.marcinchwedczuk.mobiviewer.domain.io.FieldReader;
import pl.marcinchwedczuk.mobiviewer.domain.io.Formats;
import pl.marcinchwedczuk.mobiviewer.domain.io.InvalidFileException;
import pl.marcinchwedczuk.mobiviewer.domain.structure.Field;
import pl.marcinchwedczuk.mobiviewer.domain.structure.TableContent;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * CDIC record: a part of the HUFF/CDIC phrase dictionary. Each CDIC record holds up to
 * {@code 1 << Code Bits} phrases; all CDIC records together hold <i>Phrase Count</i> phrases.
 * A phrase is a 2-byte length (bit 15 set: the phrase is literal text; clear: the phrase is itself
 * HUFF/CDIC compressed) followed by the phrase bytes.
 */
public record CdicRecord(int firstPhrase, List<Phrase> phrases, List<Field> fields) {
    /** @param literal true when the bytes are text, false when they must be decompressed */
    public record Phrase(int index, int offset, byte[] bytes, boolean literal) { }

    static final int HEADER_SIZE = 16;
    private static final HelpCatalog HELP = HelpCatalog.load(CdicRecord.class, "Cdic.help");

    public CdicRecord {
        phrases = List.copyOf(phrases);
        fields = List.copyOf(fields);
    }

    /**
     * @param firstPhrase number of phrases in the preceding CDIC records
     */
    public static CdicRecord parse(ByteBuffer file, int start, int end, int firstPhrase) throws InvalidFileException {
        var r = new FieldReader(file, start, end, "CDIC record", HELP);
        byte[] magic = r.bytes("Identifier", 4, Formats::fourCC);
        if (!new String(magic, StandardCharsets.ISO_8859_1).equals("CDIC")) {
            throw new InvalidFileException("Not a CDIC record at offset 0x%08X.".formatted(start));
        }
        long headerLength = r.u32("Header Length", n -> Formats.decimal(n) + " bytes");
        long phraseCount = r.u32("Phrase Count", n -> Formats.decimal(n) + " in all CDIC records");
        long bits = r.u32("Code Bits", n -> n + " (up to " + Formats.decimal(1L << Math.min(n, 31)) + " phrases per record)");
        if (headerLength != HEADER_SIZE || bits > 16) {
            throw new InvalidFileException("Unsupported CDIC header (length %d, code bits %d).".formatted(headerLength, bits));
        }
        int count = (int) Math.max(0, Math.min(1L << bits, phraseCount - firstPhrase));

        ByteBuffer buf = file.duplicate().order(ByteOrder.BIG_ENDIAN);
        int dataStart = start + HEADER_SIZE;
        if (dataStart + 2L * count > end) {
            throw new InvalidFileException("CDIC record at 0x%08X is too short for %d phrases.".formatted(start, count));
        }
        List<Phrase> phrases = new ArrayList<>(count);
        int minOffset = Integer.MAX_VALUE;
        for (int i = 0; i < count; i++) {
            int offset = Short.toUnsignedInt(buf.getShort(dataStart + 2 * i));
            int lengthPos = dataStart + offset;
            if (offset < 2 * count || lengthPos + 2 > end) {
                throw invalidPhrase(firstPhrase + i, start, "offset %d".formatted(offset));
            }
            int length = Short.toUnsignedInt(buf.getShort(lengthPos));
            int size = length & 0x7FFF;
            if (lengthPos + 2 + size > end) throw invalidPhrase(firstPhrase + i, start, "length %d".formatted(size));
            byte[] bytes = new byte[size];
            buf.get(lengthPos + 2, bytes);
            phrases.add(new Phrase(firstPhrase + i, offset, bytes, (length & 0x8000) != 0));
            minOffset = Math.min(minOffset, offset);
        }

        r.bytes("Phrase Offsets", 2 * count, b -> "%,d offsets".formatted(count));
        if (count > 0 && minOffset > 2 * count) {
            r.bytes("Unused Offsets", minOffset - 2 * count, Formats::unknownBytes);
        }
        r.bytes("Phrases", r.remaining(), b -> "%,d phrases, %,d bytes".formatted(count, b.length));
        return new CdicRecord(firstPhrase, phrases, r.fields());
    }

    private static InvalidFileException invalidPhrase(int index, int start, String detail) {
        return new InvalidFileException("CDIC record at 0x%08X: phrase %d has invalid %s.".formatted(start, index, detail));
    }

    /** Phrases as a table; literal phrases are shown as text, compressed ones as hex. */
    public TableContent phraseTable() {
        List<List<String>> rows = new ArrayList<>(phrases.size());
        for (Phrase p : phrases) {
            rows.add(List.of(Integer.toString(p.index()), Integer.toString(p.offset()),
                    Integer.toString(p.bytes().length), p.literal() ? "literal" : "compressed",
                    p.literal() ? Formats.quoted(new String(p.bytes(), StandardCharsets.UTF_8)) : Formats.hexPreview(p.bytes())));
        }
        return new TableContent(List.of("Phrase", "Offset", "Length", "Kind", "Bytes"), rows);
    }
}
