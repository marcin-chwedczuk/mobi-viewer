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
 * FDST record (KF8): divides the book text into flows. Flow 0 is the HTML, the following flows
 * are CSS stylesheets and SVG images referenced from it as {@code kindle:flow:NNNN}.
 */
public record FdstRecord(List<Flow> flows, List<Field> fields) {
    /** Bytes {@code [start, end)} of the decompressed book text. */
    public record Flow(long start, long end) {
        public long length() { return end - start; }
    }

    private static final HelpCatalog HELP = HelpCatalog.load(FdstRecord.class, "Fdst.help");

    public FdstRecord {
        flows = List.copyOf(flows);
        fields = List.copyOf(fields);
    }

    public static FdstRecord parse(ByteBuffer file, int start, int end) throws InvalidFileException {
        var r = new FieldReader(file, start, end, "FDST record", HELP);
        if (!Formats.fourCC(r.bytes("Identifier", 4, Formats::fourCC)).equals("\"FDST\"")) {
            throw new InvalidFileException("Not an FDST record at offset 0x%08X.".formatted(start));
        }
        long tableOffset = r.u32("Flow Table Offset", Formats::decimal);
        long count = r.u32("Flow Count", Formats::decimal);
        if (tableOffset < 12 || start + tableOffset + 8 * count > end) {
            throw new InvalidFileException("FDST flow table (offset %d, %d flows) is outside of the record."
                    .formatted(tableOffset, count));
        }
        if (tableOffset > 12) r.bytes("Unknown", (int) tableOffset - 12, Formats::unknownBytes);

        List<Flow> flows = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            int pos = r.position();
            var flow = new Flow(Integer.toUnsignedLong(file.getInt(pos)), Integer.toUnsignedLong(file.getInt(pos + 4)));
            r.bytes("Flow " + i, 8, b -> "%s–%s (%s bytes)".formatted(
                    Formats.decimal(flow.start()), Formats.decimal(flow.end()), Formats.decimal(flow.length())),
                    HELP.get("Flow"));
            if (flow.end() < flow.start()) {
                throw new InvalidFileException("FDST flow %d ends (%d) before it starts (%d).".formatted(i, flow.end(), flow.start()));
            }
            flows.add(flow);
        }
        if (r.remaining() > 0) r.bytes("Padding", r.remaining(), Formats::unknownBytes);
        return new FdstRecord(flows, r.fields());
    }
}
