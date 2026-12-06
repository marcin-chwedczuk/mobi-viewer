package pl.marcinchwedczuk.mobiviewer.domain.structure;

import java.nio.ByteBuffer;
import java.util.Objects;

/**
 * An embedded font, decoded (de-obfuscated and decompressed). Shown as a hex dump: the font is never
 * loaded into a font engine, because the file is untrusted.
 *
 * @param format e.g. {@code TrueType}, {@code OpenType (CFF)}, {@code WOFF} or {@code unknown}
 */
public record FontContent(ByteBuffer data, String format) implements NodeContent {
    public FontContent {
        Objects.requireNonNull(format, "format");
        data = data.asReadOnlyBuffer().slice();
    }
}
