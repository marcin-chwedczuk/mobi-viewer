package pl.marcinchwedczuk.mobiviewer.domain.structure;

import java.nio.ByteBuffer;
import java.util.Objects;
import java.util.OptionalInt;

/**
 * A single field of a header.
 *
 * @param name     human-readable field name
 * @param offset   absolute offset of the field in the file
 * @param raw      the field's bytes as stored in the file (read-only)
 * @param value    decoded, human-readable value
 * @param helpHtml help text in the "mini HTML" subset ({@code <p> <b> <i> <code> <ul> <li> <br>}),
 *                 empty when there is no help for the field
 * @param targetRecord the record this field points to, e.g. the FDST record; the GUI lets the user go there
 */
public record Field(String name, long offset, ByteBuffer raw, String value, String helpHtml, OptionalInt targetRecord) {
    public Field {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(value, "value");
        Objects.requireNonNull(helpHtml, "helpHtml");
        Objects.requireNonNull(targetRecord, "targetRecord");
        raw = raw.asReadOnlyBuffer().slice();
    }

    public Field(String name, long offset, ByteBuffer raw, String value, String helpHtml) {
        this(name, offset, raw, value, helpHtml, OptionalInt.empty());
    }

    public Field withTargetRecord(int record) {
        return new Field(name, offset, raw, value, helpHtml, OptionalInt.of(record));
    }

    public Field withValue(String newValue) {
        return new Field(name, offset, raw, newValue, helpHtml, targetRecord);
    }

    public int size() {
        return raw.remaining();
    }
}
