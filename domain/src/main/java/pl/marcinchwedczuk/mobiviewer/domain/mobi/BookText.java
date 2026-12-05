package pl.marcinchwedczuk.mobiviewer.domain.mobi;

import pl.marcinchwedczuk.mobiviewer.domain.io.Formats;
import pl.marcinchwedczuk.mobiviewer.domain.io.InvalidFileException;
import pl.marcinchwedczuk.mobiviewer.domain.palmdb.PalmDatabase;
import pl.marcinchwedczuk.mobiviewer.domain.palmdb.RecordEntry;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The text records of one section: their layout, decompressed contents and the whole book text.
 */
public record BookText(List<Part> records, Optional<byte[]> text, List<String> problems) {
    /**
     * @param layout       record layout, empty when it could not be parsed
     * @param decompressed decompressed bytes, empty when not available
     * @param problem      why the record could not be parsed or decompressed
     */
    public record Part(int index, Optional<TextRecord> layout, Optional<byte[]> decompressed, Optional<String> problem) { }

    public BookText {
        records = List.copyOf(records);
        problems = List.copyOf(problems);
    }

    static BookText read(PalmDatabase db, int firstRecord, int count, PalmDocHeader palmDoc, Optional<MobiHeader> mobi) {
        long extraFlags = mobi.map(MobiHeader::extraDataFlags).orElse(0L);
        Optional<String> unsupported = unsupported(palmDoc);

        List<Part> parts = new ArrayList<>();
        List<String> problems = new ArrayList<>();
        var all = new ByteArrayOutputStream();
        boolean complete = unsupported.isEmpty();

        for (int index = firstRecord; index < firstRecord + count; index++) {
            RecordEntry entry = db.records().get(index);
            if (entry.problem().isPresent()) {
                parts.add(new Part(index, Optional.empty(), Optional.empty(), Optional.of("Invalid record offset.")));
                complete = false;
                continue;
            }
            int start = (int) entry.offset();
            int end = (int) (entry.offset() + entry.size());
            try {
                TextRecord layout = TextRecord.parse(db.file(), start, end, extraFlags, b -> describe(b, palmDoc));
                if (unsupported.isPresent()) {
                    parts.add(new Part(index, Optional.of(layout), Optional.empty(), unsupported));
                    continue;
                }
                byte[] decompressed = decompress(layout.text(), palmDoc);
                all.writeBytes(decompressed);
                parts.add(new Part(index, Optional.of(layout), Optional.of(decompressed), Optional.empty()));
            } catch (InvalidFileException e) {
                parts.add(new Part(index, Optional.empty(), Optional.empty(), Optional.of(e.getMessage())));
                problems.add("Record %d: %s".formatted(index, e.getMessage()));
                complete = false;
            }
        }

        if (complete && all.size() != palmDoc.textLength()) {
            problems.add("Decompressed text has %s bytes, the PalmDOC header says %s."
                    .formatted(Formats.decimal(all.size()), Formats.decimal(palmDoc.textLength())));
        }
        return new BookText(parts, complete ? Optional.of(all.toByteArray()) : Optional.empty(), problems);
    }

    /** Why the text cannot be decompressed (encryption, unsupported compression), if it cannot. */
    static Optional<String> unsupported(PalmDocHeader palmDoc) {
        if (palmDoc.encryption() != 0) {
            return Optional.of("The text is encrypted (DRM) and cannot be shown.");
        }
        return switch (palmDoc.compression()) {
            case PalmDocHeader.COMPRESSION_NONE, PalmDocHeader.COMPRESSION_PALMDOC -> Optional.empty();
            case PalmDocHeader.COMPRESSION_HUFF_CDIC -> Optional.of("HUFF/CDIC decompression is not supported yet.");
            default -> Optional.of("Unknown compression " + palmDoc.compression() + ".");
        };
    }

    private static byte[] decompress(ByteBuffer data, PalmDocHeader palmDoc) throws InvalidFileException {
        if (palmDoc.compression() == PalmDocHeader.COMPRESSION_PALMDOC) return PalmDocCompression.decompress(data);
        byte[] copy = new byte[data.remaining()];
        data.get(data.position(), copy);
        return copy;
    }

    private static String describe(byte[] data, PalmDocHeader palmDoc) {
        String compression = switch (palmDoc.compression()) {
            case PalmDocHeader.COMPRESSION_NONE -> "uncompressed";
            case PalmDocHeader.COMPRESSION_PALMDOC -> "PalmDOC compressed";
            case PalmDocHeader.COMPRESSION_HUFF_CDIC -> "HUFF/CDIC compressed";
            default -> "unknown compression";
        };
        return Formats.decimal(data.length) + " bytes, " + compression
                + (palmDoc.encryption() != 0 ? ", encrypted" : "");
    }
}
