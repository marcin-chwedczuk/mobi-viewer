package pl.marcinchwedczuk.mobiviewer.gui.detail.hex;

import java.nio.ByteBuffer;
import java.util.AbstractList;
import java.util.RandomAccess;

/**
 * A virtual, read-only list of hex dump lines. Lines are formatted on demand, so even
 * multi-megabyte buffers can be shown in a {@code ListView} without formatting everything up front.
 * <pre>
 * 0000004E  00 00 01 04 50 00 00 00  00 00 04 BE 50 00 00 01  |....P.......P...|
 * </pre>
 */
public final class HexDumpLines extends AbstractList<String> implements RandomAccess {
    public static final int BYTES_PER_LINE = 16;

    private static final char[] HEX = "0123456789ABCDEF".toCharArray();

    private final long baseOffset;
    private final ByteBuffer data;

    public HexDumpLines(long baseOffset, ByteBuffer data) {
        this.baseOffset = baseOffset;
        this.data = data.asReadOnlyBuffer().slice();
    }

    public static String headerLine() {
        StringBuilder sb = new StringBuilder("Offset   ");
        for (int i = 0; i < BYTES_PER_LINE; i++) {
            if (i == BYTES_PER_LINE / 2) sb.append(' ');
            sb.append(' ').append(HEX[i >> 4 & 0xF]).append(HEX[i & 0xF]);
        }
        return sb.append("  ASCII").toString();
    }

    @Override
    public int size() {
        return (data.remaining() + BYTES_PER_LINE - 1) / BYTES_PER_LINE;
    }

    @Override
    public String get(int line) {
        if (line < 0 || line >= size()) throw new IndexOutOfBoundsException(line);

        int start = line * BYTES_PER_LINE;
        int count = Math.min(BYTES_PER_LINE, data.remaining() - start);

        StringBuilder sb = new StringBuilder(80);
        long offset = baseOffset + start;
        for (int shift = 28; shift >= 0; shift -= 4) {
            sb.append(HEX[(int) (offset >>> shift) & 0xF]);
        }
        sb.append(' ');

        for (int i = 0; i < BYTES_PER_LINE; i++) {
            if (i == BYTES_PER_LINE / 2) sb.append(' ');
            if (i < count) {
                int b = data.get(start + i) & 0xFF;
                sb.append(' ').append(HEX[b >> 4]).append(HEX[b & 0xF]);
            } else {
                sb.append("   ");
            }
        }

        sb.append("  |");
        for (int i = 0; i < count; i++) {
            int b = data.get(start + i) & 0xFF;
            sb.append(b >= 0x20 && b < 0x7F ? (char) b : '.');
        }
        return sb.append('|').toString();
    }
}
