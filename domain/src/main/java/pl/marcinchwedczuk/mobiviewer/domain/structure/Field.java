package pl.marcinchwedczuk.mobiviewer.domain.structure;

import java.nio.ByteBuffer;
import java.util.Objects;

/**
 * A single field of a header.
 *
 * @param name     human-readable field name
 * @param offset   absolute offset of the field in the file
 * @param raw      the field's bytes as stored in the file (read-only)
 * @param value    decoded, human-readable value
 * @param helpHtml help text in the "mini HTML" subset ({@code <p> <b> <i> <code> <ul> <li> <br>}),
 *                 empty when there is no help for the field
 */
public record Field(String name, long offset, ByteBuffer raw, String value, String helpHtml) {
    public Field {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(value, "value");
        Objects.requireNonNull(helpHtml, "helpHtml");
        raw = raw.asReadOnlyBuffer().slice();
    }

    public int size() {
        return raw.remaining();
    }
}
