package pl.marcinchwedczuk.mobiviewer.domain.structure;

import java.nio.ByteBuffer;
import java.util.Objects;

/** An embedded image (JPEG, PNG, GIF or BMP). */
public record ImageContent(ByteBuffer data, ImageFormat format) implements NodeContent {
    public ImageContent {
        Objects.requireNonNull(format, "format");
        data = data.asReadOnlyBuffer().slice();
    }
}
