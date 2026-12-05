package pl.marcinchwedczuk.mobiviewer.domain.mobi;

import pl.marcinchwedczuk.mobiviewer.domain.help.HelpCatalog;
import pl.marcinchwedczuk.mobiviewer.domain.io.FieldReader;
import pl.marcinchwedczuk.mobiviewer.domain.io.Formats;
import pl.marcinchwedczuk.mobiviewer.domain.io.InvalidFileException;
import pl.marcinchwedczuk.mobiviewer.domain.structure.Field;

import java.nio.ByteBuffer;
import java.util.List;
import java.util.Map;

/**
 * The first 16 bytes of record 0 (of each section in joint MOBI 6 + KF8 files).
 */
public record PalmDocHeader(int compression, long textLength, int textRecordCount, int textRecordSize,
                            int encryption, List<Field> fields) {
    public static final int SIZE = 16;

    public static final int COMPRESSION_NONE = 1;
    public static final int COMPRESSION_PALMDOC = 2;
    public static final int COMPRESSION_HUFF_CDIC = 17480;

    private static final HelpCatalog HELP = HelpCatalog.load(PalmDocHeader.class, "PalmDocHeader.help");
    private static final Map<Long, String> COMPRESSIONS = Map.of(
            (long) COMPRESSION_NONE, "none",
            (long) COMPRESSION_PALMDOC, "PalmDOC",
            (long) COMPRESSION_HUFF_CDIC, "HUFF/CDIC");
    private static final Map<Long, String> ENCRYPTIONS = Map.of(
            0L, "none",
            1L, "old Mobipocket",
            2L, "Mobipocket");

    public PalmDocHeader {
        fields = List.copyOf(fields);
    }

    /**
     * @param start absolute offset of the header record
     * @param end   absolute offset where the header record ends
     */
    public static PalmDocHeader parse(ByteBuffer file, int start, int end) throws InvalidFileException {
        var r = new FieldReader(file, start, end, "PalmDOC header", HELP);
        int compression = r.u16("Compression", v -> Formats.named(v, COMPRESSIONS));
        r.u16("Unused", Formats::decimal);
        long textLength = r.u32("Text Length", v -> Formats.decimal(v) + " bytes");
        int recordCount = r.u16("Text Record Count", Formats::decimal);
        int recordSize = r.u16("Text Record Size", Formats::decimal);
        int encryption = r.u16("Encryption Type", v -> Formats.named(v, ENCRYPTIONS));
        r.u16("Unknown", Formats::hex16);
        return new PalmDocHeader(compression, textLength, recordCount, recordSize, encryption, r.fields());
    }
}
