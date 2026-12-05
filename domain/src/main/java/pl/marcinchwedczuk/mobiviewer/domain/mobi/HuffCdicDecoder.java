package pl.marcinchwedczuk.mobiviewer.domain.mobi;

import pl.marcinchwedczuk.mobiviewer.domain.io.InvalidFileException;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.util.List;

/**
 * HUFF/CDIC decompression: a canonical Huffman code (HUFF record) whose symbols are phrases
 * from the dictionary (CDIC records). Phrases may themselves be compressed; they are expanded
 * on first use and cached.
 */
public final class HuffCdicDecoder {
    private static final long MASK32 = 0xFFFF_FFFFL;

    private final int[] cacheLength = new int[HuffRecord.CACHE_ENTRIES];
    private final boolean[] cacheTerminal = new boolean[HuffRecord.CACHE_ENTRIES];
    private final long[] cacheMaxCode = new long[HuffRecord.CACHE_ENTRIES];
    private final long[] minCode = new long[33];
    private final long[] maxCode = new long[33];

    private final byte[][] phrases;
    /** 0 = compressed, 1 = being expanded (detects cycles), 2 = expanded or literal. */
    private final byte[] state;

    public HuffCdicDecoder(HuffRecord huff, List<CdicRecord> cdics) throws InvalidFileException {
        for (int i = 0; i < HuffRecord.CACHE_ENTRIES; i++) {
            long v = huff.cacheEntries()[i];
            int length = (int) (v & 0x1F);
            boolean terminal = (v & 0x80) != 0;
            if (length == 0 || (length <= 8 && !terminal)) {
                throw new InvalidFileException("Invalid HUFF cache table entry %d: 0x%08X.".formatted(i, v));
            }
            cacheLength[i] = length;
            cacheTerminal[i] = terminal;
            cacheMaxCode[i] = (((v >>> 8) + 1) << (32 - length)) - 1;
        }
        // Index 0 is a sentinel for code length 0, as in the reference implementation.
        maxCode[0] = MASK32;
        for (int length = 1; length <= 32; length++) {
            minCode[length] = huff.baseEntries()[2 * (length - 1)] << (32 - length);
            maxCode[length] = ((huff.baseEntries()[2 * (length - 1) + 1] + 1) << (32 - length)) - 1;
        }

        int total = cdics.stream().mapToInt(c -> c.phrases().size()).sum();
        phrases = new byte[total][];
        state = new byte[total];
        int i = 0;
        for (CdicRecord cdic : cdics) {
            for (CdicRecord.Phrase p : cdic.phrases()) {
                phrases[i] = p.bytes();
                state[i] = (byte) (p.literal() ? 2 : 0);
                i++;
            }
        }
    }

    public byte[] decompress(ByteBuffer data) throws InvalidFileException {
        byte[] bytes = new byte[data.remaining()];
        data.get(data.position(), bytes);
        var out = new ByteArrayOutputStream(bytes.length * 3);
        unpack(bytes, out, 0);
        return out.toByteArray();
    }

    private void unpack(byte[] data, ByteArrayOutputStream out, int depth) throws InvalidFileException {
        if (depth > 32) throw new InvalidFileException("HUFF/CDIC phrases are nested too deeply.");
        // Padded with 8 zero bytes: the loop below always reads 64 bits ahead.
        ByteBuffer input = ByteBuffer.wrap(java.util.Arrays.copyOf(data, data.length + 8));
        long bitsLeft = 8L * data.length;
        int pos = 0;
        long x = input.getLong(pos);
        int n = 32;
        while (true) {
            if (n <= 0) {
                pos += 4;
                x = input.getLong(pos);
                n += 32;
            }
            long code = (x >>> n) & MASK32;

            int index = (int) (code >>> 24);
            int length = cacheLength[index];
            long max = cacheMaxCode[index];
            if (!cacheTerminal[index]) {
                while (code < minCode[length]) {
                    if (++length > 32) throw new InvalidFileException("Invalid HUFF/CDIC code 0x%08X.".formatted(code));
                }
                max = maxCode[length];
            }

            n -= length;
            bitsLeft -= length;
            if (bitsLeft < 0) break;

            long phrase = (max - code) >>> (32 - length);
            if (phrase < 0 || phrase >= phrases.length) {
                throw new InvalidFileException("HUFF/CDIC code refers to phrase %d, the dictionary has %d."
                        .formatted(phrase, phrases.length));
            }
            out.writeBytes(expand((int) phrase, depth));
        }
    }

    private byte[] expand(int phrase, int depth) throws InvalidFileException {
        if (state[phrase] == 2) return phrases[phrase];
        if (state[phrase] == 1) throw new InvalidFileException("HUFF/CDIC phrase %d refers to itself.".formatted(phrase));
        state[phrase] = 1;
        var out = new ByteArrayOutputStream(phrases[phrase].length * 3);
        unpack(phrases[phrase], out, depth + 1);
        phrases[phrase] = out.toByteArray();
        state[phrase] = 2;
        return phrases[phrase];
    }
}
