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

    /** Decompresses the text data of one record. */
    @FunctionalInterface
    interface Decompressor {
        byte[] decompress(ByteBuffer data) throws InvalidFileException;
    }

    /**
     * The length the decompressed text must have.
     *
     * @param source where the length comes from, completes "the ... says"
     */
    record ExpectedLength(long bytes, String source) { }

    /**
     * @param expected     the length the decompressed text must have
     * @param decompressor decompresses text data, used only when {@code unavailable} is empty
     * @param unavailable  why the text cannot be decompressed (encryption, unsupported compression...)
     */
    static BookText read(PalmDatabase db, int firstRecord, int count, PalmDocHeader palmDoc, long extraFlags,
                         ExpectedLength expected, Decompressor decompressor, Optional<String> unavailable) {
        Optional<String> unsupported = unavailable;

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
                byte[] decompressed = decompressor.decompress(layout.text());
                all.writeBytes(decompressed);
                parts.add(new Part(index, Optional.of(layout), Optional.of(decompressed), Optional.empty()));
            } catch (InvalidFileException e) {
                parts.add(new Part(index, Optional.empty(), Optional.empty(), Optional.of(e.getMessage())));
                problems.add("Record %d: %s".formatted(index, e.getMessage()));
                complete = false;
            }
        }

        if (complete && all.size() != expected.bytes()) {
            problems.add("Decompressed text has %s bytes, the %s says %s."
                    .formatted(Formats.decimal(all.size()), expected.source(), Formats.decimal(expected.bytes())));
        }
        return new BookText(parts, complete ? Optional.of(all.toByteArray()) : Optional.empty(), problems);
    }

    static byte[] copy(ByteBuffer data) {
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
