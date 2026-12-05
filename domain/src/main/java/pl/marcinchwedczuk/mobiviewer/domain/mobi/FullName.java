package pl.marcinchwedczuk.mobiviewer.domain.mobi;

import pl.marcinchwedczuk.mobiviewer.domain.help.HelpCatalog;
import pl.marcinchwedczuk.mobiviewer.domain.io.FieldReader;
import pl.marcinchwedczuk.mobiviewer.domain.io.Formats;
import pl.marcinchwedczuk.mobiviewer.domain.io.InvalidFileException;
import pl.marcinchwedczuk.mobiviewer.domain.structure.Field;

import java.nio.ByteBuffer;
import java.nio.charset.Charset;
import java.util.List;
import java.util.Optional;

/**
 * The rest of the header record after the MOBI / EXTH headers: padding, the book's full title, and
 * more padding up to the end of the record. Shown together so that every byte of record 0 is accounted for.
 */
public record FullName(Optional<String> title, List<Field> fields) {
    private static final HelpCatalog HELP = HelpCatalog.load(FullName.class, "FullName.help");

    public FullName {
        fields = List.copyOf(fields);
    }

    /**
     * @param start       absolute offset where the MOBI or EXTH header ends
     * @param recordStart absolute offset of the header record; the full name offset is relative to it
     * @param recordEnd   absolute offset where the header record ends
     */
    public static FullName parse(ByteBuffer file, int start, int recordStart, int recordEnd, MobiHeader mobi)
            throws InvalidFileException {
        var r = new FieldReader(file, start, recordEnd, "header record", HELP);
        Charset charset = TextEncoding.charset(mobi.textEncoding());
        long nameStart = recordStart + mobi.fullNameOffset();
        long nameEnd = nameStart + mobi.fullNameLength();

        Optional<String> title = Optional.empty();
        if (nameStart >= start && nameEnd <= recordEnd) {
            if (nameStart > start) r.bytes("Padding Before Full Name", (int) (nameStart - start), Formats::unknownBytes);
            byte[] name = r.bytes("Full Name", (int) mobi.fullNameLength(),
                    b -> Formats.quoted(new String(b, charset)));
            title = Optional.of(new String(name, charset));
        }
        if (r.remaining() > 0) {
            String rest = title.isPresent() ? "Padding After Full Name" : "Unknown (rest of record)";
            r.bytes(rest, r.remaining(), Formats::unknownBytes);
        }
        return new FullName(title, r.fields());
    }
}
