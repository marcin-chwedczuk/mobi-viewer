package pl.marcinchwedczuk.mobiviewer.domain.mobi;

import pl.marcinchwedczuk.mobiviewer.domain.io.InvalidFileException;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;

/**
 * PalmDOC compression, a simple LZ77 variant. Each input byte {@code c} is:
 * <ul>
 * <li>{@code 0x00}, {@code 0x09-0x7F} &ndash; a literal byte</li>
 * <li>{@code 0x01-0x08} &ndash; the number of following bytes to copy literally</li>
 * <li>{@code 0x80-0xBF} &ndash; with the next byte, a 14-bit pair: 11 bits distance back in the output,
 *     3 bits length - 3</li>
 * <li>{@code 0xC0-0xFF} &ndash; a space followed by the byte {@code c ^ 0x80}</li>
 * </ul>
 */
public final class PalmDocCompression {
    private PalmDocCompression() { }

    public static byte[] decompress(ByteBuffer input) throws InvalidFileException {
        var out = new Output(input.remaining() * 2);
        int i = input.position();
        int end = input.limit();
        while (i < end) {
            int c = input.get(i++) & 0xFF;
            if (c >= 0x01 && c <= 0x08) {
                if (i + c > end) throw corrupted(i - 1, "literal run of %d bytes goes past the end of data".formatted(c));
                for (int k = 0; k < c; k++) out.write(input.get(i++) & 0xFF);
            } else if (c < 0x80) {
                out.write(c);
            } else if (c < 0xC0) {
                if (i >= end) throw corrupted(i - 1, "back reference is missing its second byte");
                int pair = ((c << 8) | (input.get(i++) & 0xFF)) & 0x3FFF;
                int distance = pair >> 3;
                int length = (pair & 0x07) + 3;
                if (distance == 0 || distance > out.size()) {
                    throw corrupted(i - 2, "back reference distance %d, only %d bytes decompressed so far"
                            .formatted(distance, out.size()));
                }
                for (int k = 0; k < length; k++) out.write(out.byteAt(out.size() - distance));
            } else {
                out.write(' ');
                out.write(c ^ 0x80);
            }
        }
        return out.toByteArray();
    }

    private static InvalidFileException corrupted(int position, String message) {
        return new InvalidFileException("Corrupted PalmDOC data at input byte %d: %s.".formatted(position, message));
    }

    /** ByteArrayOutputStream with read access to bytes already written (needed for back references). */
    private static final class Output extends ByteArrayOutputStream {
        Output(int capacity) { super(capacity); }

        int byteAt(int index) { return buf[index] & 0xFF; }
    }
}
