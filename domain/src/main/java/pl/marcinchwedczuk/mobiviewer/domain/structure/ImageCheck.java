package pl.marcinchwedczuk.mobiviewer.domain.structure;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Optional;

/**
 * Reads the size of an image (and the number of frames of a GIF) from its header, without decoding it,
 * and says whether it is safe to decode. Images come from an untrusted file: a few hundred bytes can
 * declare an image that needs gigabytes when decoded, or thousands of animation frames.
 */
public final class ImageCheck {
    /** Most pixels of one decoded image (4 bytes each when decoded). */
    public static final long MAX_PIXELS = 40_000_000L;
    /** Most pixels of all frames of an animated GIF together (all frames are decoded at once). */
    public static final long MAX_ANIMATION_PIXELS = 64_000_000L;
    public static final int MAX_SIDE = 30_000;
    public static final int MAX_FRAMES = 1_000;

    /** @param frames 1 for all formats but GIF */
    public record Header(int width, int height, int frames) { }

    /** Either the header of an image that can be decoded, or why it should not be. */
    public record Result(Optional<Header> header, Optional<String> problem) {
        public boolean safe() { return problem.isEmpty(); }

        static Result ok(Header header) { return new Result(Optional.of(header), Optional.empty()); }
        static Result refused(Optional<Header> header, String problem) { return new Result(header, Optional.of(problem)); }
    }

    private ImageCheck() { }

    public static Result check(ImageContent image) {
        ByteBuffer data = image.data().duplicate().order(ByteOrder.BIG_ENDIAN);
        Header header;
        try {
            header = switch (image.format()) {
                case PNG -> png(data);
                case GIF -> gif(data);
                case JPEG -> jpeg(data);
                case BMP -> bmp(data);
                case UNKNOWN -> null;
            };
        } catch (IndexOutOfBoundsException | IllegalArgumentException e) {
            return Result.refused(Optional.empty(), "The image header is truncated or malformed.");
        }
        if (header == null) return Result.refused(Optional.empty(), "Unknown image format.");
        if (header.width() <= 0 || header.height() <= 0) {
            return Result.refused(Optional.of(header), "The image declares an invalid size %d × %d.".formatted(header.width(), header.height()));
        }
        if (header.width() > MAX_SIDE || header.height() > MAX_SIDE) {
            return Result.refused(Optional.of(header), "The image is too large to show: %,d × %,d px (at most %,d px a side)."
                    .formatted(header.width(), header.height(), MAX_SIDE));
        }
        long pixels = (long) header.width() * header.height();
        if (pixels > MAX_PIXELS) {
            return Result.refused(Optional.of(header), "The image is too large to show: %,d × %,d px (at most %,d megapixels)."
                    .formatted(header.width(), header.height(), MAX_PIXELS / 1_000_000));
        }
        if (header.frames() > MAX_FRAMES) {
            return Result.refused(Optional.of(header), "The animation has too many frames to show: %,d (at most %,d)."
                    .formatted(header.frames(), MAX_FRAMES));
        }
        if (pixels * header.frames() > MAX_ANIMATION_PIXELS) {
            return Result.refused(Optional.of(header), "The animation is too large to show: %,d frames of %,d × %,d px."
                    .formatted(header.frames(), header.width(), header.height()));
        }
        return Result.ok(header);
    }

    private static Header png(ByteBuffer d) {
        // Signature (8), IHDR chunk length (4) and type (4), then width and height.
        if (d.getLong(0) != 0x89504E470D0A1A0AL || d.getInt(12) != 0x49484452) throw new IllegalArgumentException("not PNG");
        return new Header(d.getInt(16), d.getInt(20), 1);
    }

    private static Header bmp(ByteBuffer d) {
        d.order(ByteOrder.LITTLE_ENDIAN);
        if (d.get(0) != 'B' || d.get(1) != 'M') throw new IllegalArgumentException("not BMP");
        int infoSize = d.getInt(14);
        if (infoSize == 12) return new Header(Short.toUnsignedInt(d.getShort(18)), Short.toUnsignedInt(d.getShort(20)), 1);
        int height = d.getInt(22);
        // Negative height: rows stored top-down.
        return new Header(d.getInt(18), height == Integer.MIN_VALUE ? -1 : Math.abs(height), 1);
    }

    private static final int MAX_JPEG_SEGMENTS = 10_000;

    private static Header jpeg(ByteBuffer d) {
        if (Short.toUnsignedInt(d.getShort(0)) != 0xFFD8) throw new IllegalArgumentException("not JPEG");
        int pos = 2;
        for (int segments = 0; segments < MAX_JPEG_SEGMENTS; segments++) {
            if (d.get(pos) != (byte) 0xFF) throw new IllegalArgumentException("no marker");
            while (d.get(pos) == (byte) 0xFF) pos++; // fill bytes
            int marker = Byte.toUnsignedInt(d.get(pos++));
            if (marker == 0xD9 || marker == 0xDA) break; // end of image, or scan data before any frame header
            if (marker == 0x01 || (marker >= 0xD0 && marker <= 0xD7)) continue; // no length
            int length = Short.toUnsignedInt(d.getShort(pos));
            if (length < 2) throw new IllegalArgumentException("bad segment length");
            boolean frame = marker >= 0xC0 && marker <= 0xCF && marker != 0xC4 && marker != 0xC8 && marker != 0xCC;
            if (frame) {
                // Length (2), precision (1), height (2), width (2).
                return new Header(Short.toUnsignedInt(d.getShort(pos + 5)), Short.toUnsignedInt(d.getShort(pos + 3)), 1);
            }
            pos += length;
        }
        throw new IllegalArgumentException("no frame header");
    }

    private static Header gif(ByteBuffer d) {
        d.order(ByteOrder.LITTLE_ENDIAN);
        if (d.get(0) != 'G' || d.get(1) != 'I' || d.get(2) != 'F') throw new IllegalArgumentException("not GIF");
        int width = Short.toUnsignedInt(d.getShort(6));
        int height = Short.toUnsignedInt(d.getShort(8));
        int flags = Byte.toUnsignedInt(d.get(10));
        int pos = 13 + ((flags & 0x80) != 0 ? 3 * (2 << (flags & 7)) : 0);
        int frames = 0;
        // Count image descriptors; stop past the frame limit, the image is refused anyway. A truncated
        // block ends the count: the decoder shows the frames before it.
        try {
            while (pos < d.limit() && frames <= MAX_FRAMES) {
                int block = Byte.toUnsignedInt(d.get(pos++));
                if (block == 0x3B) break; // trailer
                if (block == 0x21) { // extension: label, then sub-blocks
                    pos = skipSubBlocks(d, pos + 1);
                } else if (block == 0x2C) { // image descriptor (9 bytes), local color table, LZW code size, sub-blocks
                    width = Math.max(width, Short.toUnsignedInt(d.getShort(pos + 4)));
                    height = Math.max(height, Short.toUnsignedInt(d.getShort(pos + 6)));
                    int local = Byte.toUnsignedInt(d.get(pos + 8));
                    frames++;
                    pos += 9 + ((local & 0x80) != 0 ? 3 * (2 << (local & 7)) : 0);
                    pos = skipSubBlocks(d, pos + 1);
                } else {
                    break; // garbage after the last frame; the decoder stops there too
                }
            }
        } catch (IndexOutOfBoundsException e) {
            // truncated: keep the frames counted so far
        }
        return new Header(width, height, Math.max(frames, 1));
    }

    private static int skipSubBlocks(ByteBuffer d, int pos) {
        while (true) {
            int size = Byte.toUnsignedInt(d.get(pos));
            pos += 1 + size;
            if (size == 0) return pos;
        }
    }
}
