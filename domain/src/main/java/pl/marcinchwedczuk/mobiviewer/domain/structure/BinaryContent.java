package pl.marcinchwedczuk.mobiviewer.domain.structure;

import java.nio.ByteBuffer;

/**
 * Raw bytes, shown as a hex dump.
 *
 * @param baseOffset absolute offset in the file of the first byte of {@code data}
 */
public record BinaryContent(long baseOffset, ByteBuffer data) implements NodeContent {
    public BinaryContent {
        if (baseOffset < 0) throw new IllegalArgumentException("baseOffset < 0");
        data = data.asReadOnlyBuffer().slice();
    }
}
