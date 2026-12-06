package pl.marcinchwedczuk.mobiviewer.domain.mobi;

import pl.marcinchwedczuk.mobiviewer.domain.help.HelpCatalog;
import pl.marcinchwedczuk.mobiviewer.domain.io.FieldReader;
import pl.marcinchwedczuk.mobiviewer.domain.io.Formats;
import pl.marcinchwedczuk.mobiviewer.domain.io.InvalidFileException;
import pl.marcinchwedczuk.mobiviewer.domain.structure.Field;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;

/**
 * FONT record (KF8): an embedded font, optionally XOR-obfuscated and zlib-compressed.
 * Only the first {@value #OBFUSCATED_BYTES} bytes of the data are obfuscated, with a repeating key.
 *
 * @param font    the decoded font file, when it could be decoded
 * @param problem why the font could not be decoded
 */
public record FontRecord(Optional<byte[]> font, Optional<String> problem, List<Field> fields) {
    public static final int FLAG_ZLIB = 0x1;
    public static final int FLAG_XOR = 0x2;
    static final int OBFUSCATED_BYTES = 1040;
    static final int HEADER_SIZE = 24;

    private static final HelpCatalog HELP = HelpCatalog.load(FontRecord.class, "Font.help");

    public FontRecord {
        fields = List.copyOf(fields);
    }

    public static FontRecord parse(ByteBuffer file, int start, int end) throws InvalidFileException {
        var r = new FieldReader(file, start, end, "FONT record", HELP);
        if (!Formats.fourCC(r.bytes("Identifier", 4, Formats::fourCC)).equals("\"FONT\"")) {
            throw new InvalidFileException("Not a FONT record at offset 0x%08X.".formatted(start));
        }
        long size = r.u32("Decoded Size", n -> Formats.decimal(n) + " bytes");
        long flags = r.u32("Flags", n -> Formats.flags32(n, "zlib compressed", "XOR obfuscated"));
        long dataOffset = r.u32("Data Offset", Formats::decimal);
        long keyLength = r.u32("XOR Key Length", n -> Formats.decimal(n) + " bytes");
        long keyOffset = r.u32("XOR Key Offset", Formats::decimal);
        int length = end - start;
        if (dataOffset < HEADER_SIZE || dataOffset > length) {
            throw new InvalidFileException("FONT data offset %d is outside of the record.".formatted(dataOffset));
        }
        boolean xor = (flags & FLAG_XOR) != 0 && keyLength > 0;
        if (xor && (keyOffset < HEADER_SIZE || keyOffset + keyLength > length)) {
            throw new InvalidFileException("FONT XOR key (offset %d, %d bytes) is outside of the record."
                    .formatted(keyOffset, keyLength));
        }

        // The key and the data, in file order; the data runs to the end of the record.
        record Part(String name, long offset) { }
        List<Part> parts = new ArrayList<>(List.of(new Part("Font Data", dataOffset)));
        if (xor) parts.add(new Part("XOR Key", keyOffset));
        parts.sort(Comparator.comparingLong(Part::offset));
        for (int i = 0; i < parts.size(); i++) {
            Part part = parts.get(i);
            long partEnd = part.name().equals("XOR Key") ? keyOffset + keyLength
                    : i + 1 < parts.size() ? parts.get(i + 1).offset() : length;
            if (start + part.offset() < r.position()) {
                throw new InvalidFileException("FONT record parts overlap at offset %d.".formatted(part.offset()));
            }
            if (start + part.offset() > r.position()) {
                r.bytes("Unknown", (int) (start + part.offset() - r.position()), Formats::unknownBytes);
            }
            r.bytes(part.name(), (int) (partEnd - part.offset()), part.name().equals("XOR Key")
                    ? Formats::hexPreview : b -> "%s bytes".formatted(Formats.decimal(b.length)));
        }
        if (r.remaining() > 0) r.bytes("Unknown", r.remaining(), Formats::unknownBytes);

        byte[] data = new byte[length - (int) dataOffset];
        file.get(start + (int) dataOffset, data);
        if (xor) {
            byte[] key = new byte[(int) keyLength];
            file.get(start + (int) keyOffset, key);
            for (int i = 0; i < Math.min(OBFUSCATED_BYTES, data.length); i++) data[i] ^= key[i % key.length];
        }
        if ((flags & FLAG_ZLIB) != 0) {
            try {
                data = inflate(data, size);
            } catch (DataFormatException e) {
                return new FontRecord(Optional.empty(), Optional.of("The font data cannot be decompressed: " + e.getMessage()),
                        r.fields());
            }
        }
        if (data.length != size) {
            return new FontRecord(Optional.of(data), Optional.of("The decoded font has %s bytes, the FONT header says %s."
                    .formatted(Formats.decimal(data.length), Formats.decimal(size))), r.fields());
        }
        return new FontRecord(Optional.of(data), Optional.empty(), r.fields());
    }

    private static byte[] inflate(byte[] data, long expected) throws DataFormatException {
        var inflater = new Inflater();
        try {
            inflater.setInput(data);
            var out = new java.io.ByteArrayOutputStream((int) Math.min(expected, 64 << 20));
            byte[] buffer = new byte[64 * 1024];
            while (!inflater.finished()) {
                int n = inflater.inflate(buffer);
                if (n == 0 && (inflater.needsInput() || inflater.needsDictionary())) {
                    throw new DataFormatException("unexpected end of compressed data");
                }
                out.write(buffer, 0, n);
            }
            return out.toByteArray();
        } finally {
            inflater.end();
        }
    }

    /** Font file type from its first bytes. */
    public static String fontType(byte[] font) {
        if (font.length < 4) return "unknown";
        int magic = ByteBuffer.wrap(font).getInt(0);
        return switch (magic) {
            case 0x00010000, 0x74727565 -> "TrueType";   // "true"
            case 0x4F54544F -> "OpenType (CFF)";        // "OTTO"
            case 0x774F4646 -> "WOFF";                  // "wOFF"
            case 0x774F4632 -> "WOFF2";                 // "wOF2"
            default -> "unknown";
        };
    }
}
