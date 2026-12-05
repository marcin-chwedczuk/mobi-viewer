package pl.marcinchwedczuk.mobiviewer.domain.mobi;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * A tiny HUFF/CDIC dictionary: every code is 2 bits long and code {@code c} selects phrase {@code 3 - c}.
 * <pre>
 * phrase 0  "a"   literal          code 11
 * phrase 1  "b"   literal          code 10
 * phrase 2  "cd"  literal          code 01
 * phrase 3  0xEE  compressed       code 00   (11 10 11 10 = phrases 0 1 0 1 = "abab")
 * </pre>
 * So the byte {@code 0x1F} (00 01 11 11) decompresses to "abab" + "cd" + "a" + "a".
 */
final class HuffCdicTestData {
    static final byte[] COMPRESSED = { 0x1F };
    static final String DECOMPRESSED = "ababcdaa";

    private HuffCdicTestData() { }

    static byte[] huff() {
        int cacheBe = 24, baseBe = cacheBe + 1024, cacheLe = baseBe + 256, baseLe = cacheLe + 1024;
        ByteBuffer b = ByteBuffer.allocate(baseLe + 256);
        b.put("HUFF".getBytes()).putInt(24).putInt(cacheBe).putInt(baseBe).putInt(cacheLe).putInt(baseLe);
        int entry = (3 << 8) | 0x80 | 2; // max code 3, terminal, length 2
        for (int i = 0; i < 256; i++) {
            b.putInt(cacheBe + 4 * i, entry);
            b.order(ByteOrder.LITTLE_ENDIAN).putInt(cacheLe + 4 * i, entry).order(ByteOrder.BIG_ENDIAN);
        }
        return b.array();
    }

    static byte[] cdic() {
        return cdic(4, new byte[][] { "a".getBytes(), "b".getBytes(), "cd".getBytes(), { (byte) 0xEE } },
                new boolean[] { true, true, true, false });
    }

    static byte[] cdic(int phraseCount, byte[][] phrases, boolean[] literal) {
        var data = new ByteArrayOutputStream();
        var offsets = ByteBuffer.allocate(2 * phrases.length);
        int offset = 2 * phrases.length;
        for (int i = 0; i < phrases.length; i++) {
            offsets.putShort((short) offset);
            int length = phrases[i].length | (literal[i] ? 0x8000 : 0);
            data.write(length >> 8);
            data.write(length);
            data.writeBytes(phrases[i]);
            offset += 2 + phrases[i].length;
        }
        var out = new ByteArrayOutputStream();
        out.writeBytes(ByteBuffer.allocate(16).put("CDIC".getBytes()).putInt(16).putInt(phraseCount).putInt(2).array());
        out.writeBytes(offsets.array());
        out.writeBytes(data.toByteArray());
        if (out.size() % 2 != 0) out.write(0);
        return out.toByteArray();
    }
}
