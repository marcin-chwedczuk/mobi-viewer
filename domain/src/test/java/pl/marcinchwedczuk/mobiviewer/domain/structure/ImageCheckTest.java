package pl.marcinchwedczuk.mobiviewer.domain.structure;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;

class ImageCheckTest {
    private static ImageCheck.Result check(ImageFormat format, byte[] bytes) {
        return ImageCheck.check(new ImageContent(ByteBuffer.wrap(bytes), format));
    }

    static byte[] png(int width, int height) {
        return ByteBuffer.allocate(33).putLong(0x89504E470D0A1A0AL).putInt(13).putInt(0x49484452)
                .putInt(width).putInt(height).put(new byte[] { 8, 6, 0, 0, 0 }).array();
    }

    static byte[] jpeg(int width, int height) {
        var out = new ByteArrayOutputStream();
        out.writeBytes(new byte[] { (byte) 0xFF, (byte) 0xD8 });
        out.writeBytes(new byte[] { (byte) 0xFF, (byte) 0xE0, 0, 4, 'J', 'F' });                  // APP0
        out.writeBytes(new byte[] { (byte) 0xFF, (byte) 0xFF });                                   // fill bytes
        out.writeBytes(ByteBuffer.allocate(10).put((byte) 0xFF).put((byte) 0xC0).putShort((short) 8).put((byte) 8)
                .putShort((short) height).putShort((short) width).put((byte) 3).array());          // SOF0
        out.writeBytes(new byte[] { (byte) 0xFF, (byte) 0xD9 });
        return out.toByteArray();
    }

    /** A GIF with the given number of frames, each a 1-pixel image with an empty data sub-block. */
    static byte[] gif(int width, int height, int frames) {
        var out = new ByteArrayOutputStream();
        out.writeBytes("GIF89a".getBytes());
        out.writeBytes(ByteBuffer.allocate(7).order(ByteOrder.LITTLE_ENDIAN).putShort((short) width).putShort((short) height)
                .put((byte) 0x80).put((byte) 0).put((byte) 0).array());                            // global table of 2 colors
        out.writeBytes(new byte[6]);
        out.writeBytes(new byte[] { 0x21, (byte) 0xF9, 4, 0, 0, 0, 0, 0 });                         // graphic control extension
        for (int i = 0; i < frames; i++) {
            out.write(0x2C);
            out.writeBytes(ByteBuffer.allocate(9).order(ByteOrder.LITTLE_ENDIAN).putShort((short) 0).putShort((short) 0)
                    .putShort((short) 1).putShort((short) 1).put((byte) 0).array());
            out.writeBytes(new byte[] { 2, 2, 0x4C, 0x01, 0 });                                    // LZW size, 2-byte block, end
        }
        out.write(0x3B);
        return out.toByteArray();
    }

    @Test
    void ordinary_images_are_safe() {
        assertThat(check(ImageFormat.PNG, png(800, 600)).header()).hasValue(new ImageCheck.Header(800, 600, 1));
        assertThat(check(ImageFormat.JPEG, jpeg(817, 1302)).header()).hasValue(new ImageCheck.Header(817, 1302, 1));
        assertThat(check(ImageFormat.GIF, gif(40, 30, 3)).header()).hasValue(new ImageCheck.Header(40, 30, 3));
        assertThat(check(ImageFormat.PNG, png(800, 600)).safe()).isTrue();
    }

    @Test
    void decompression_bombs_are_refused() {
        ImageCheck.Result png = check(ImageFormat.PNG, png(60_000, 60_000));
        assertThat(png.safe()).isFalse();
        assertThat(png.problem()).hasValueSatisfying(p -> assertThat(p).contains("60,000 × 60,000"));

        ImageCheck.Result jpeg = check(ImageFormat.JPEG, jpeg(20_000, 20_000)); // each side allowed, 400 MP not
        assertThat(jpeg.problem()).hasValueSatisfying(p -> assertThat(p).contains("megapixels"));

        assertThat(check(ImageFormat.PNG, png(-1, 10)).problem()).hasValueSatisfying(p -> assertThat(p).contains("invalid size"));
        assertThat(check(ImageFormat.PNG, png(0, 10)).safe()).isFalse();
    }

    @Test
    void animations_with_too_many_or_too_large_frames_are_refused() {
        assertThat(check(ImageFormat.GIF, gif(10, 10, ImageCheck.MAX_FRAMES + 1)).problem())
                .hasValueSatisfying(p -> assertThat(p).contains("too many frames"));
        assertThat(check(ImageFormat.GIF, gif(4000, 4000, 5)).problem())     // 16 MP a frame, 80 MP in all
                .hasValueSatisfying(p -> assertThat(p).contains("animation is too large"));
        assertThat(check(ImageFormat.GIF, gif(4000, 4000, 3)).safe()).isTrue();
    }

    @Test
    void truncated_gif_counts_the_frames_before_the_cut() {
        byte[] full = gif(10, 10, 4);
        byte[] cut = Arrays.copyOf(full, full.length - 3); // inside the last frame
        assertThat(check(ImageFormat.GIF, cut).header()).hasValue(new ImageCheck.Header(10, 10, 4));
    }

    @Test
    void bmp_size_comes_from_the_info_header() {
        ByteBuffer bmp = ByteBuffer.allocate(54).order(ByteOrder.LITTLE_ENDIAN);
        bmp.put(0, (byte) 'B').put(1, (byte) 'M').putInt(14, 40).putInt(18, 300).putInt(22, -200); // top-down
        assertThat(check(ImageFormat.BMP, bmp.array()).header()).hasValue(new ImageCheck.Header(300, 200, 1));
        bmp.putInt(22, Integer.MIN_VALUE);
        assertThat(check(ImageFormat.BMP, bmp.array()).safe()).isFalse();
    }

    @Test
    void malformed_headers_are_refused_not_thrown() {
        assertThat(check(ImageFormat.PNG, new byte[] { (byte) 0x89, 'P' }).problem())
                .hasValueSatisfying(p -> assertThat(p).contains("truncated or malformed"));
        assertThat(check(ImageFormat.JPEG, new byte[] { (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 1 }).safe()).isFalse();
        assertThat(check(ImageFormat.JPEG, new byte[] { (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xD9 }).safe()).isFalse();
        assertThat(check(ImageFormat.UNKNOWN, png(10, 10)).safe()).isFalse();
    }

    @Test
    void every_prefix_and_random_corruption_is_handled() {
        Random random = new Random(42);
        for (byte[] image : new byte[][] { png(100, 100), jpeg(100, 100), gif(100, 100, 3) }) {
            for (ImageFormat format : ImageFormat.values()) {
                for (int length = 0; length <= image.length; length++) {
                    check(format, Arrays.copyOf(image, length)); // must not throw
                }
                for (int i = 0; i < 2000; i++) {
                    byte[] corrupt = image.clone();
                    corrupt[random.nextInt(corrupt.length)] = (byte) random.nextInt(256);
                    check(format, corrupt);
                }
            }
        }
    }
}
