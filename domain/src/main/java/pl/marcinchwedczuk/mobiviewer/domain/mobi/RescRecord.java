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
 * RESC record (KF8): parameters such as {@code size=682&version=1&type=1}, then an XML fragment of the
 * original OPF (metadata and spine) up to a zero byte, then zero padding.
 */
public record RescRecord(String parameters, String xml, List<Field> fields) {
    private static final HelpCatalog HELP = HelpCatalog.load(RescRecord.class, "Resc.help");

    public RescRecord {
        fields = List.copyOf(fields);
    }

    public static RescRecord parse(ByteBuffer file, int start, int end) throws InvalidFileException {
        var r = new FieldReader(file, start, end, "RESC record", HELP);
        if (!Formats.fourCC(r.bytes("Identifier", 4, Formats::fourCC)).equals("\"RESC\"")) {
            throw new InvalidFileException("Not a RESC record at offset 0x%08X.".formatted(start));
        }
        long headerLength = r.u32("Header Length", n -> Formats.decimal(n) + " bytes");
        r.u32("Unknown 0x08", Formats::decimal);
        long parametersLength = r.u32("Parameters Length", n -> Formats.decimal(n) + " bytes");
        if (headerLength < 16 || headerLength > end - start) {
            throw new InvalidFileException("Unsupported RESC header length %d.".formatted(headerLength));
        }
        if (headerLength > 16) r.bytes("Unknown", (int) headerLength - 16, Formats::unknownBytes);
        if (parametersLength > r.remaining()) {
            throw new InvalidFileException("RESC parameters (%d bytes) run past the end of the record.".formatted(parametersLength));
        }
        String parameters = new String(r.bytes("Parameters", (int) parametersLength,
                b -> Formats.quoted(new String(b, StandardCharsets.UTF_8))), StandardCharsets.UTF_8);

        int xmlEnd = r.position();
        while (xmlEnd < end && file.get(xmlEnd) != 0) xmlEnd++;
        String xml = new String(r.bytes("Resources XML", xmlEnd - r.position(),
                b -> "%s bytes of XML".formatted(Formats.decimal(b.length))), StandardCharsets.UTF_8);
        if (r.remaining() > 0) r.bytes("Padding", r.remaining(), Formats::unknownBytes);
        return new RescRecord(parameters, xml, r.fields());
    }
}
