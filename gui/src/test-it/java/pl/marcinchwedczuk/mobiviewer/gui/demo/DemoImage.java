package pl.marcinchwedczuk.mobiviewer.gui.demo;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.zip.CRC32;
import java.util.zip.DeflaterOutputStream;

/** Generates a small gradient PNG, so that the demo needs no binary resources. */
final class DemoImage {
    private DemoImage() { }

    static byte[] png(int width, int height) {
        try {
            var raw = new ByteArrayOutputStream();
            try (var deflater = new DeflaterOutputStream(raw)) {
                for (int y = 0; y < height; y++) {
                    deflater.write(0); // filter: none
                    for (int x = 0; x < width; x++) {
                        boolean grid = x % 40 == 0 || y % 40 == 0;
                        deflater.write(grid ? 255 : 40 + 180 * x / width);
                        deflater.write(grid ? 255 : 60 + 120 * y / height);
                        deflater.write(grid ? 255 : 160);
                    }
                }
            }

            var out = new ByteArrayOutputStream();
            var data = new DataOutputStream(out);
            data.write(new byte[] { (byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n' });

            var ihdr = new ByteArrayOutputStream();
            var ihdrData = new DataOutputStream(ihdr);
            ihdrData.writeInt(width);
            ihdrData.writeInt(height);
            ihdrData.write(new byte[] { 8, 2, 0, 0, 0 }); // 8-bit RGB, no interlace

            chunk(data, "IHDR", ihdr.toByteArray());
            chunk(data, "IDAT", raw.toByteArray());
            chunk(data, "IEND", new byte[0]);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void chunk(DataOutputStream out, String type, byte[] content) throws IOException {
        byte[] typeBytes = type.getBytes(StandardCharsets.US_ASCII);
        CRC32 crc = new CRC32();
        crc.update(typeBytes);
        crc.update(content);

        out.writeInt(content.length);
        out.write(typeBytes);
        out.write(content);
        out.writeInt((int) crc.getValue());
    }
}
