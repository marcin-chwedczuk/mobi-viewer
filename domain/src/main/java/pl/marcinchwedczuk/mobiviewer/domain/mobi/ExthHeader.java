package pl.marcinchwedczuk.mobiviewer.domain.mobi;

import pl.marcinchwedczuk.mobiviewer.domain.help.HelpCatalog;
import pl.marcinchwedczuk.mobiviewer.domain.io.FieldReader;
import pl.marcinchwedczuk.mobiviewer.domain.io.Formats;
import pl.marcinchwedczuk.mobiviewer.domain.io.InvalidFileException;
import pl.marcinchwedczuk.mobiviewer.domain.structure.Field;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;

/**
 * EXTH header: book metadata stored as a list of (type, length, data) records.
 * It directly follows the MOBI header when bit 0x40 of the MOBI header's EXTH flags is set.
 */
public record ExthHeader(int start, int end, List<Entry> entries, List<Field> fields) {
    /** One EXTH record; {@code data} excludes the 8-byte type and length. */
    public record Entry(int type, byte[] data) {
        public long asInteger() {
            return data.length <= 8 ? Formats.unsignedBigEndian(data) : -1;
        }
    }

    public static final int COVER_OFFSET = 201;
    public static final int THUMBNAIL_OFFSET = 202;
    public static final int KF8_BOUNDARY_OFFSET = 121;

    private static final int ENTRY_HEADER_SIZE = 8;
    private static final HelpCatalog HELP = HelpCatalog.load(ExthHeader.class, "Exth.help");
    private static final Map<Long, String> CREATOR_SOFTWARE = Map.of(
            1L, "mobigen", 2L, "Mobipocket Creator", 200L, "KindleGen for Windows",
            201L, "KindleGen for Linux", 202L, "KindleGen for Mac");
    private static final Map<String, String> DOCUMENT_TYPES = Map.of(
            "EBOK", "book", "EBSP", "book sample", "PDOC", "personal document", "MAGZ", "magazine", "NWPR", "newspaper");

    public ExthHeader {
        entries = List.copyOf(entries);
        fields = List.copyOf(fields);
    }

    /**
     * Describes how record numbers in EXTH values are resolved.
     *
     * @param firstImageRecord  from the MOBI header, {@code 0xFFFFFFFF} when there are no images
     * @param headerRecordIndex index of the header record, record numbers in KF8 parts are relative to it
     * @param recordCount       number of records in the file, to detect offsets pointing outside of it
     */
    public record Context(Charset charset, long firstImageRecord, int headerRecordIndex, int recordCount) { }

    /**
     * @param start absolute offset of the EXTH header, right after the MOBI header
     * @param end   absolute offset where the header record ends
     */
    public static ExthHeader parse(ByteBuffer file, int start, int end, Context context) throws InvalidFileException {
        var r = new FieldReader(file, start, end, "EXTH header", HELP);
        byte[] magic = r.bytes("Identifier", 4, Formats::fourCC);
        if (!new String(magic, StandardCharsets.ISO_8859_1).equals("EXTH")) {
            throw new InvalidFileException("EXTH flag is set, but there is no \"EXTH\" at offset 0x%08X.".formatted(start));
        }
        long length = r.u32("Header Length", n -> Formats.decimal(n) + " bytes");
        long count = r.u32("Record Count", Formats::decimal);
        r.limit((int) Math.min(start + length, end));

        ByteBuffer buf = file.duplicate().order(ByteOrder.BIG_ENDIAN);
        List<Entry> entries = new ArrayList<>();
        for (long i = 0; i < count; i++) {
            int entryStart = r.position();
            if (r.remaining() < ENTRY_HEADER_SIZE) {
                throw new InvalidFileException("EXTH record %d at offset 0x%08X does not fit in the EXTH header."
                        .formatted(i, entryStart));
            }
            int type = buf.getInt(entryStart);
            long entryLength = Integer.toUnsignedLong(buf.getInt(entryStart + 4));
            if (entryLength < ENTRY_HEADER_SIZE || entryLength > r.remaining()) {
                throw new InvalidFileException("EXTH record %d (type %d) at offset 0x%08X has invalid length %d."
                        .formatted(i, type, entryStart, entryLength));
            }

            Optional<ExthType> known = ExthType.of(type);
            String name = known.map(t -> t.name() + " (" + type + ")").orElse("Unknown (" + type + ")");
            String help = HELP.get(Integer.toString(type));
            if (help.isEmpty()) help = HELP.get("unknown");

            byte[] whole = r.bytes(name, (int) entryLength,
                    b -> format(type, known, Arrays.copyOfRange(b, ENTRY_HEADER_SIZE, b.length), context), help);
            entries.add(new Entry(type, Arrays.copyOfRange(whole, ENTRY_HEADER_SIZE, whole.length)));
        }
        if (r.remaining() > 0) {
            r.bytes("Padding", r.remaining(), Formats::unknownBytes);
        }
        ExthHeader exth = new ExthHeader(start, r.position(), entries, r.fields());
        return exth.withImageLinks(context);
    }

    /** Links the cover and thumbnail offset fields to their image records. Entry fields follow the 3 header fields. */
    private ExthHeader withImageLinks(Context context) {
        List<Field> linked = new ArrayList<>(fields);
        for (int i = 0; i < entries.size(); i++) {
            int type = entries.get(i).type();
            if (type != COVER_OFFSET && type != THUMBNAIL_OFFSET) continue;
            OptionalLong record = imageRecordOf(type, context);
            if (record.isPresent()) linked.set(3 + i, linked.get(3 + i).withTargetRecord((int) record.getAsLong()));
        }
        return new ExthHeader(start, end, entries, linked);
    }

    private static String format(int type, Optional<ExthType> known, byte[] data, Context context) {
        if (known.isEmpty()) return guess(data, context.charset());
        ExthType.Kind kind = known.get().kind();
        if (kind == ExthType.Kind.STRING) {
            String text = new String(data, context.charset());
            if (type == 501) {
                String description = DOCUMENT_TYPES.get(text);
                if (description != null) return Formats.quoted(text) + " (" + description + ")";
            }
            return Formats.quoted(text);
        }
        if (kind == ExthType.Kind.INTEGER && data.length >= 1 && data.length <= 8) {
            long value = Formats.unsignedBigEndian(data);
            return switch (type) {
                case COVER_OFFSET, THUMBNAIL_OFFSET -> imageRecord(value, context);
                case KF8_BOUNDARY_OFFSET -> value + " (KF8 header record)";
                case 204 -> Formats.named(value, CREATOR_SOFTWARE);
                case 115, 203 -> value + (value == 0 ? " (no)" : value == 1 ? " (yes)" : "");
                case 404 -> value + (value == 1 ? " (text-to-speech disabled)" : "");
                case 116 -> Formats.decimal(value) + " (text position)";
                default -> Formats.decimal(value);
            };
        }
        return Formats.hexPreview(data);
    }

    /** Cover and thumbnail offsets count from the first image record. */
    private static String imageRecord(long value, Context context) {
        if (value == 0xFFFF_FFFFL) return "none (0xFFFFFFFF)";
        if (context.firstImageRecord() == 0xFFFF_FFFFL) return Long.toString(value);
        long record = context.headerRecordIndex() + context.firstImageRecord() + value;
        return value + (record < context.recordCount() ? " → record " + record : " (points outside of the file)");
    }

    /** Unknown types: show text when the data looks like text, otherwise numbers or hex. */
    private static String guess(byte[] data, Charset charset) {
        String text = new String(data, charset);
        if (Formats.isPrintable(text)) return Formats.quoted(text);
        if (data.length == 1 || data.length == 2 || data.length == 4 || data.length == 8) {
            return Formats.decimal(Formats.unsignedBigEndian(data)) + " (" + Formats.hexPreview(data) + ")";
        }
        return Formats.hexPreview(data);
    }

    public Optional<Entry> first(int type) {
        return entries.stream().filter(e -> e.type() == type).findFirst();
    }

    /** Absolute record number of the cover image (EXTH 201), if any. */
    public OptionalLong coverRecord(Context context) {
        return imageRecordOf(COVER_OFFSET, context);
    }

    /** Absolute record number of the thumbnail image (EXTH 202), if any. */
    public OptionalLong thumbnailRecord(Context context) {
        return imageRecordOf(THUMBNAIL_OFFSET, context);
    }

    private OptionalLong imageRecordOf(int type, Context context) {
        Optional<Entry> entry = first(type);
        if (entry.isEmpty() || context.firstImageRecord() == 0xFFFF_FFFFL) return OptionalLong.empty();
        long offset = entry.get().asInteger();
        if (offset < 0 || offset == 0xFFFF_FFFFL) return OptionalLong.empty();
        long record = context.headerRecordIndex() + context.firstImageRecord() + offset;
        return record < context.recordCount() ? OptionalLong.of(record) : OptionalLong.empty();
    }
}
