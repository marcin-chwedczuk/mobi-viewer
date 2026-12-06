package pl.marcinchwedczuk.mobiviewer.domain.mobi;

import pl.marcinchwedczuk.mobiviewer.domain.help.HelpCatalog;
import pl.marcinchwedczuk.mobiviewer.domain.io.FieldReader;
import pl.marcinchwedczuk.mobiviewer.domain.io.Formats;
import pl.marcinchwedczuk.mobiviewer.domain.io.InvalidFileException;
import pl.marcinchwedczuk.mobiviewer.domain.structure.Field;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Records with a fixed, mostly undocumented layout: FLIS, FCIS, DATP and the marker records
 * (BOUNDARY, EOF, padding). Their fields cover the whole record.
 */
final class SmallRecords {
    private static final HelpCatalog FLIS = HelpCatalog.load(SmallRecords.class, "Flis.help");
    private static final HelpCatalog FCIS = HelpCatalog.load(SmallRecords.class, "Fcis.help");
    private static final HelpCatalog DATP = HelpCatalog.load(SmallRecords.class, "Datp.help");
    private static final HelpCatalog MARKERS = HelpCatalog.load(SmallRecords.class, "Markers.help");

    private SmallRecords() { }

    /** FLIS: written by kindlegen with the same values in every file; meaning unknown. */
    static List<Field> flis(ByteBuffer file, int start, int end) throws InvalidFileException {
        var r = new FieldReader(file, start, end, "FLIS record", FLIS);
        identifier(r, "FLIS");
        unknownWords(r, start, FLIS);
        return r.fields();
    }

    /**
     * FCIS: mostly constant values and the text length.
     *
     * @param textLength the PalmDOC Text Length, to compare with
     */
    static List<Field> fcis(ByteBuffer file, int start, int end, long textLength) throws InvalidFileException {
        var r = new FieldReader(file, start, end, "FCIS record", FCIS);
        identifier(r, "FCIS");
        r.u32("Unknown 0x04", SmallRecords::word);
        r.u32("Unknown 0x08", SmallRecords::word);
        r.u32("Unknown 0x0C", SmallRecords::word);
        r.u32("Unknown 0x10", SmallRecords::word);
        r.u32("Text Length", n -> Formats.decimal(n) + (n == textLength
                ? " (same as PalmDOC Text Length)" : " (PalmDOC Text Length is %s)".formatted(Formats.decimal(textLength))));
        unknownWords(r, start, FCIS);
        return r.fields();
    }

    /** DATP: an undocumented KF8 record. */
    static List<Field> datp(ByteBuffer file, int start, int end) throws InvalidFileException {
        var r = new FieldReader(file, start, end, "DATP record", DATP);
        identifier(r, "DATP");
        r.u32("Unknown 0x04", SmallRecords::word);
        if (r.remaining() > 0) r.bytes("Data", r.remaining(), Formats::unknownBytes);
        return r.fields();
    }

    static List<Field> boundary(ByteBuffer file, int start, int end) throws InvalidFileException {
        var r = new FieldReader(file, start, end, "BOUNDARY record", MARKERS);
        r.bytes("Boundary Marker", 8, b -> Formats.quoted(new String(b, StandardCharsets.ISO_8859_1)));
        rest(r);
        return r.fields();
    }

    static List<Field> eof(ByteBuffer file, int start, int end) throws InvalidFileException {
        var r = new FieldReader(file, start, end, "EOF record", MARKERS);
        r.bytes("End of File Marker", 4, Formats::hexPreview);
        rest(r);
        return r.fields();
    }

    static List<Field> padding(ByteBuffer file, int start, int end) throws InvalidFileException {
        var r = new FieldReader(file, start, end, "padding record", MARKERS);
        if (r.remaining() > 0) r.bytes("Padding", r.remaining(), Formats::unknownBytes);
        return r.fields();
    }

    private static void identifier(FieldReader r, String expected) throws InvalidFileException {
        if (!Formats.fourCC(r.bytes("Identifier", 4, Formats::fourCC)).equals(Formats.quoted(expected))) {
            throw new InvalidFileException("Not a %s record.".formatted(expected));
        }
    }

    /** E.g. {@code 65 (0x00000041)} */
    static String word(long value) {
        return value < 10 ? Long.toString(value) : "%s (%s)".formatted(Formats.decimal(value), Formats.hex32(value));
    }

    /** The rest of the record as 4-byte words of unknown meaning, named by their offset. */
    private static void unknownWords(FieldReader r, int start, HelpCatalog help) throws InvalidFileException {
        while (r.remaining() >= 4) {
            int offset = r.position() - start;
            String name = "Unknown 0x%02X".formatted(offset);
            String specific = help.get(name);
            r.bytes(name, 4, b -> word(Formats.unsignedBigEndian(b)), specific.isEmpty() ? help.get("Unknown") : specific);
        }
        if (r.remaining() > 0) r.bytes("Unknown", r.remaining(), Formats::unknownBytes);
    }

    private static void rest(FieldReader r) throws InvalidFileException {
        if (r.remaining() > 0) r.bytes("Unknown", r.remaining(), Formats::unknownBytes);
    }
}
