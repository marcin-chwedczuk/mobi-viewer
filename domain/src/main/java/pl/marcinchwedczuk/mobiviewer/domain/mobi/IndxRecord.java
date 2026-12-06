package pl.marcinchwedczuk.mobiviewer.domain.mobi;

import pl.marcinchwedczuk.mobiviewer.domain.help.HelpCatalog;
import pl.marcinchwedczuk.mobiviewer.domain.io.FieldReader;
import pl.marcinchwedczuk.mobiviewer.domain.io.Formats;
import pl.marcinchwedczuk.mobiviewer.domain.io.InvalidFileException;
import pl.marcinchwedczuk.mobiviewer.domain.structure.Field;
import pl.marcinchwedczuk.mobiviewer.domain.structure.TableContent;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * An INDX record. An index is a primary record (INDX header and TAGX: the tags entries may have),
 * followed by data records holding the entries. Both kinds end with an IDXT section: the offsets of
 * the entries (data records) or of the index record descriptors (primary record).
 * <p>
 * Every byte of the record is covered by {@link #fields()}.
 */
public record IndxRecord(Header header, List<Tag> tags, int controlByteCount, List<Descriptor> descriptors,
                         List<Entry> entries, Optional<Ordt> ordt, List<Field> fields) {

    /**
     * Values of the INDX header used by readers. The TAGX section follows the header, so it starts at
     * {@code headerLength}; dictionaries make the header longer by appending the index name.
     */
    public record Header(long headerLength, long idxtOffset, long count, long encoding, long totalCount,
                         long cncxCount, long ordtEntryCount, long ordt1Offset, long ordt2Offset, String name) { }

    /**
     * ORDT tables of dictionary indexes. Entry names are then sequences of 16-bit codes: a code below
     * the table size stands for the character in {@code characters} (ORDT2), any other code for
     * the Unicode character with that number. {@code sortValues} (ORDT1) has one value per code,
     * presumably the sort order; it is not needed to read the index.
     */
    public record Ordt(List<Integer> sortValues, List<Integer> characters) {
        public Ordt {
            sortValues = List.copyOf(sortValues);
            characters = List.copyOf(characters);
        }

        /**
         * Ligatures: an ORDT2 value below 0x20 is not a character but a ligature, written as its code followed
         * by the code of the ligature's second letter (e.g. ß as [5][s], which sorts like "ss"). Found in sample
         * dictionaries: 2 œ (cœur), 3 Æ (Æsir), 4 æ (Sjælland), 5 ß (abbeißen). 1 Œ is assumed, by the pattern.
         */
        private static final Map<Integer, String> LIGATURES = Map.of(
                1, "\u0152E", 2, "\u0153e", 3, "\u00C6E", 4, "\u00E6e", 5, "\u00DFs");

        String decode(ByteBuffer file, int pos, int length) {
            var text = new StringBuilder(length / 2);
            for (int i = 0; i + 1 < length; i += 2) {
                int code = u16(file, pos + i);
                int value = code < characters.size() ? characters.get(code) : code;
                String ligature = code < characters.size() ? LIGATURES.get(value) : null;
                if (ligature != null) {
                    text.append(ligature.charAt(0));
                    // Skip the second letter, which is part of the ligature.
                    if (i + 3 < length && charAt(file, pos + i + 2) == ligature.charAt(1)) i += 2;
                } else {
                    text.appendCodePoint(value);
                }
            }
            return text.toString();
        }

        private int charAt(ByteBuffer file, int pos) {
            int code = u16(file, pos);
            return code < characters.size() ? characters.get(code) : code;
        }

        /** Code, sort value (ORDT1) and character (ORDT2) of each code. */
        public TableContent table() {
            List<List<String>> rows = new ArrayList<>(characters.size());
            for (int i = 0; i < characters.size(); i++) {
                int c = characters.get(i);
                rows.add(List.of(Integer.toString(i), "0x%04X".formatted(i), Integer.toString(sortValues.get(i)),
                        "U+%04X".formatted(c), c < 0x20 ? "" : Character.toString(c)));
            }
            return new TableContent(List.of("#", "Code", "ORDT1 Value", "ORDT2 Unicode", "Character"), rows);
        }
    }

    /** A TAGX entry; entries with {@code endFlag} set separate the control bytes. */
    public record Tag(int tag, int valuesPerEntry, int mask, boolean endFlag) { }

    /** Primary record: the last entry and the entry count of one data record. */
    public record Descriptor(String lastEntry, int entryCount) { }

    /**
     * An index entry: an identifier and the values of the tags present in it.
     *
     * @param unused bytes after the values, before the next entry (padding)
     */
    public record Entry(int offset, String ident, byte[] rawIdent, Map<Integer, List<Long>> values, int size, int unused) {
        public Entry {
            values = Collections.unmodifiableMap(new LinkedHashMap<>(values));
        }

        public Entry(int offset, String ident, Map<Integer, List<Long>> values, int size, int unused) {
            this(offset, ident, new byte[0], values, size, unused);
        }

        /** E.g. {@code 1: 939 · 6: 1, 36} */
        String describeValues() {
            return values.entrySet().stream()
                    .map(e -> e.getKey() + ": " + e.getValue().stream().map(String::valueOf).collect(Collectors.joining(", ")))
                    .collect(Collectors.joining(" · "));
        }
    }

    public static final int MIN_HEADER_LENGTH = 184;
    /** Where the index name starts, when there is one: right after the fixed part of the header. */
    private static final int NAME_OFFSET = 192;
    private static final HelpCatalog HELP = HelpCatalog.load(IndxRecord.class, "Indx.help");

    public IndxRecord {
        Objects.requireNonNull(ordt);
        tags = List.copyOf(tags);
        descriptors = List.copyOf(descriptors);
        entries = List.copyOf(entries);
        fields = List.copyOf(fields);
    }

    public boolean isPrimary() { return !tags.isEmpty(); }

    /** Parses the primary record of an index. */
    public static IndxRecord parsePrimary(ByteBuffer file, int start, int end, IndexKind kind, Charset charset)
            throws InvalidFileException {
        var r = new FieldReader(file, start, end, "INDX record", HELP);
        Header h = readHeader(r, start, end, true);

        if (h.headerLength() + 12 > end - start) {
            throw new InvalidFileException("No room for the TAGX section after the %d-byte INDX header.".formatted(h.headerLength()));
        }
        byte[] magic = r.bytes("TAGX", 4, Formats::fourCC);
        if (!fourCC(magic).equals("TAGX")) throw new InvalidFileException("Missing TAGX section in the primary INDX record.");
        long length = r.u32("TAGX Length", n -> Formats.decimal(n) + " bytes");
        long controlBytes = r.u32("Control Byte Count", Formats::decimal);
        if (length < 12 || (length - 12) % 4 != 0 || length - 12 > r.remaining() || controlBytes == 0 || controlBytes > 16) {
            throw new InvalidFileException("Invalid TAGX section (length %d, %d control bytes).".formatted(length, controlBytes));
        }
        List<Tag> tags = new ArrayList<>();
        int controlByte = 1;
        for (int i = 0; i < (length - 12) / 4; i++) {
            int pos = r.position();
            var tag = new Tag(u8(file, pos), u8(file, pos + 1), u8(file, pos + 2), u8(file, pos + 3) != 0);
            if (!tag.endFlag() && tag.mask() == 0) {
                throw new InvalidFileException("TAGX entry for tag %d has an empty mask.".formatted(tag.tag()));
            }
            String value = tag.endFlag()
                    ? "end of control byte %d".formatted(controlByte++)
                    : "%s, %d value%s per entry, mask 0x%02X".formatted(kind.describeTag(tag.tag()), tag.valuesPerEntry(),
                            tag.valuesPerEntry() == 1 ? "" : "s", tag.mask());
            r.bytes("TAGX Entry " + (i + 1), 4, b -> value, HELP.get("TAGX Entry"));
            tags.add(tag);
        }
        if (controlByte - 1 != controlBytes) {
            throw new InvalidFileException("TAGX declares %d control bytes, but has %d end markers."
                    .formatted(controlBytes, controlByte - 1));
        }

        Optional<Ordt> ordt = readOrdt(file, start, end, h);
        int[] offsets = idxtOffsets(file, start, end, h);
        List<Descriptor> descriptors = new ArrayList<>();
        for (int i = 0; i < offsets.length; i++) {
            int pos = start + offsets[i];
            skipTo(r, pos, "Unknown");
            if (pos + 1 > end) throw new InvalidFileException("Index record descriptor %d is outside of the record.".formatted(i + 1));
            int identLength = u8(file, pos);
            if (pos + 3 + identLength > end) {
                throw new InvalidFileException("Index record descriptor %d is outside of the record.".formatted(i + 1));
            }
            String ident = ident(file, pos + 1, identLength, ordt, charset);
            int count = u16(file, pos + 1 + identLength);
            descriptors.add(new Descriptor(ident, count));
            r.bytes("Index Record " + (i + 1), 3 + identLength,
                    b -> "last entry %s, %,d entries".formatted(Formats.quoted(ident), count), HELP.get("Index Record"));
        }
        readIdxt(r, start, h, "Index Record Offsets", ordt.isEmpty());
        if (ordt.isPresent()) readOrdtFields(r, start, h);
        return new IndxRecord(h, tags, (int) controlBytes, descriptors, List.of(), ordt, r.fields());
    }

    /** Parses a data record, using the tags from the primary record. */
    public static IndxRecord parseData(ByteBuffer file, int start, int end, IndxRecord primary, Charset charset)
            throws InvalidFileException {
        var r = new FieldReader(file, start, end, "INDX record", HELP);
        Header h = readHeader(r, start, end, false);
        int[] offsets = idxtOffsets(file, start, end, h);

        List<Entry> entries = new ArrayList<>();
        for (int i = 0; i < offsets.length; i++) {
            int from = start + offsets[i];
            int to = i + 1 < offsets.length ? start + offsets[i + 1] : start + (int) h.idxtOffset();
            if (from < r.position() || to < from) {
                throw new InvalidFileException("Index entry %d has invalid offset %d.".formatted(i + 1, offsets[i]));
            }
            skipTo(r, from, "Unknown");
            Entry entry = parseEntry(file, from, to, primary, charset, i + 1);
            entries.add(entry);
            r.bytes("Entry " + (i + 1), entry.size() - entry.unused(),
                    b -> Formats.quoted(entry.ident()) + (entry.values().isEmpty() ? "" : " · " + entry.describeValues()),
                    HELP.get("Entry"));
            if (entry.unused() > 0) r.bytes("Padding", entry.unused(), Formats::unknownBytes);
        }
        readIdxt(r, start, h, "Entry Offsets", true);
        return new IndxRecord(h, List.of(), 0, List.of(), entries, Optional.empty(), r.fields());
    }

    private static Header readHeader(FieldReader r, int start, int end, boolean primary) throws InvalidFileException {
        if (!fourCC(r.bytes("Identifier", 4, Formats::fourCC)).equals("INDX")) {
            throw new InvalidFileException("Not an INDX record at offset 0x%08X.".formatted(start));
        }
        long headerLength = r.u32("Header Length", n -> Formats.decimal(n) + " bytes");
        if (headerLength < MIN_HEADER_LENGTH || headerLength > end - start) {
            throw new InvalidFileException("Unsupported INDX header length %d.".formatted(headerLength));
        }
        r.u32("Unknown 0x08", Formats::hex32);
        r.u32("Index Type", Formats::decimal);
        r.u32("Unknown 0x10", Formats::decimal);
        long idxt = r.u32("IDXT Offset", Formats::decimal);
        long count = r.u32(primary ? "Index Record Count" : "Entry Count", Formats::decimal);
        long encoding = r.u32("Text Encoding",
                n -> n == MobiHeader.NO_RECORD ? "none (0xFFFFFFFF)" : Formats.named(n, MobiHeader.ENCODINGS));
        r.u32("Language", n -> n == MobiHeader.NO_RECORD ? "none (0xFFFFFFFF)" : Languages.describe(n));
        long total = r.u32("Total Entry Count", Formats::decimal);
        r.u32("ORDT Offset", Formats::decimal);
        r.u32("LIGT Offset", Formats::decimal);
        r.u32("LIGT Count", Formats::decimal);
        long cncx = r.u32("CNCX Record Count", Formats::decimal);
        r.bytes("Unknown 0x38", 0xA4 - 0x38, Formats::unknownBytes);
        r.u32("ORDT Count", Formats::decimal);
        long ordtEntries = r.u32("ORDT Entry Count", Formats::decimal);
        long ordt1 = r.u32("ORDT1 Offset", Formats::decimal);
        long ordt2 = r.u32("ORDT2 Offset", Formats::decimal);
        long nameOffset = r.u32("Index Name Offset", Formats::decimal);
        String name = "";
        if (headerLength >= NAME_OFFSET) {
            long nameLength = r.u32("Index Name Length", n -> Formats.decimal(n) + " bytes");
            r.u32("Unknown 0xBC", Formats::hex32);
            if (nameLength > 0 && nameOffset == NAME_OFFSET && NAME_OFFSET + nameLength <= headerLength) {
                byte[] bytes = r.bytes("Index Name", (int) nameLength,
                        b -> Formats.quoted(new String(b, java.nio.charset.StandardCharsets.ISO_8859_1)));
                name = new String(bytes, java.nio.charset.StandardCharsets.ISO_8859_1);
            }
        }
        if (r.position() < start + headerLength) {
            r.bytes("Unknown (rest of header)", start + (int) headerLength - r.position(), Formats::unknownBytes);
        }
        return new Header(headerLength, idxt, count, encoding, total, cncx, ordtEntries, ordt1, ordt2, name);
    }

    /** Offsets listed in the IDXT section, checked to be inside the record and in order. */
    private static int[] idxtOffsets(ByteBuffer file, int start, int end, Header h) throws InvalidFileException {
        long idxt = start + h.idxtOffset();
        if (h.idxtOffset() < h.headerLength() || idxt + 4 + 2 * h.count() > end) {
            throw new InvalidFileException("IDXT offset %d with %d entries is outside of the INDX record."
                    .formatted(h.idxtOffset(), h.count()));
        }
        if (file.getInt((int) idxt) != 0x49445854) { // "IDXT"
            throw new InvalidFileException("No IDXT section at offset %d of the INDX record.".formatted(h.idxtOffset()));
        }
        int[] offsets = new int[(int) h.count()];
        for (int i = 0; i < offsets.length; i++) {
            offsets[i] = u16(file, (int) idxt + 4 + 2 * i);
            if (offsets[i] < h.headerLength() || offsets[i] >= h.idxtOffset() || (i > 0 && offsets[i] <= offsets[i - 1])) {
                throw new InvalidFileException("IDXT offset %d of entry %d is invalid.".formatted(offsets[i], i + 1));
            }
        }
        return offsets;
    }

    private static void readIdxt(FieldReader r, int start, Header h, String offsetsName, boolean toEnd)
            throws InvalidFileException {
        skipTo(r, start + (int) h.idxtOffset(), "Padding");
        r.bytes("IDXT", 4, Formats::fourCC);
        int count = (int) h.count();
        r.bytes(offsetsName, 2 * count, b -> count == 1 ? "1 offset" : "%,d offsets".formatted(count), HELP.get("IDXT Offsets"));
        if (toEnd) readRest(r);
    }

    /** Covers the rest of the record: padding, or a section of unknown format (e.g. SPL1 in dictionaries). */
    private static void readRest(FieldReader r) throws InvalidFileException {
        int n = r.remaining();
        if (n == 0) return;
        byte[] head = new byte[Math.min(4, n)];
        r.peek(head);
        String fourCC = fourCC(head);
        if (n >= 8 && fourCC.chars().allMatch(c -> (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9'))) {
            r.bytes("Unknown Section", n, b -> "%s section, %,d bytes (format not known)".formatted(fourCC, n));
        } else {
            r.bytes("Padding", n, Formats::unknownBytes);
        }
    }

    /**
     * Reads the ORDT tables, which follow IDXT. Both are "ORDT" followed by one 16-bit value per code.
     * Read before the descriptors, which need them, and covered by fields later.
     */
    private static Optional<Ordt> readOrdt(ByteBuffer file, int start, int end, Header h) throws InvalidFileException {
        if (h.ordtEntryCount() == 0) return Optional.empty();
        long n = h.ordtEntryCount();
        for (long offset : new long[] { h.ordt1Offset(), h.ordt2Offset() }) {
            if (offset < h.headerLength() || start + offset + 4 + 2 * n > end
                    || file.getInt(start + (int) offset) != 0x4F524454) { // "ORDT"
                throw new InvalidFileException("The INDX header declares %d ORDT entries, but there is no ORDT table at offset %d."
                        .formatted(n, offset));
            }
        }
        List<Integer> sortValues = new ArrayList<>();
        List<Integer> characters = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            sortValues.add(u16(file, start + (int) h.ordt1Offset() + 4 + 2 * i));
            characters.add(u16(file, start + (int) h.ordt2Offset() + 4 + 2 * i));
        }
        return Optional.of(new Ordt(sortValues, characters));
    }

    private static void readOrdtFields(FieldReader r, int start, Header h) throws InvalidFileException {
        int n = (int) h.ordtEntryCount();
        skipTo(r, start + (int) h.ordt1Offset(), "Padding");
        r.bytes("ORDT1", 4, Formats::fourCC);
        r.bytes("ORDT1 Values", 2 * n, b -> "%,d values".formatted(n));
        skipTo(r, start + (int) h.ordt2Offset(), "Padding");
        r.bytes("ORDT2", 4, Formats::fourCC);
        r.bytes("ORDT2 Characters", 2 * n, b -> "%,d characters".formatted(n));
        readRest(r);
    }

    /** Covers the bytes up to {@code target} with a field, if there are any. */
    private static void skipTo(FieldReader r, int target, String name) throws InvalidFileException {
        if (target < r.position()) {
            throw new InvalidFileException("INDX record parts overlap at offset 0x%08X.".formatted(target));
        }
        if (target > r.position()) r.bytes(name, target - r.position(), Formats::unknownBytes);
    }

    /**
     * An entry: identifier length (1 byte), identifier, control bytes, then the tag values as
     * forward varints. Which tags are present, and how many values they have, is given by the
     * control bytes masked with the TAGX masks.
     */
    static Entry parseEntry(ByteBuffer file, int from, int to, IndxRecord primary, Charset charset, int number)
            throws InvalidFileException {
        var in = new Cursor(file, from, to, number);
        int identLength = in.u8();
        String ident = ident(file, in.pos, in.need(identLength), primary.ordt(), charset);
        byte[] rawIdent = new byte[identLength];
        file.get(in.pos, rawIdent);
        in.pos += identLength;
        int[] control = new int[primary.controlByteCount()];
        for (int i = 0; i < control.length; i++) control[i] = in.u8();

        // Tags present: value count, or the number of bytes holding the values.
        record Present(Tag tag, int valueCount, long valueBytes) { }
        List<Present> present = new ArrayList<>();
        int controlIndex = 0;
        for (Tag tag : primary.tags()) {
            if (tag.endFlag()) {
                controlIndex++;
                continue;
            }
            int value = control[controlIndex] & tag.mask();
            if (value == 0) continue;
            if (value == tag.mask() && Integer.bitCount(tag.mask()) > 1) {
                present.add(new Present(tag, -1, in.varint()));
            } else {
                present.add(new Present(tag, value >> Integer.numberOfTrailingZeros(tag.mask()), -1));
            }
        }

        Map<Integer, List<Long>> values = new LinkedHashMap<>();
        for (Present p : present) {
            List<Long> list = new ArrayList<>();
            if (p.valueCount() >= 0) {
                for (int i = 0; i < p.valueCount() * p.tag().valuesPerEntry(); i++) list.add(in.varint());
            } else {
                int end = in.pos + (int) Math.min(p.valueBytes(), Integer.MAX_VALUE);
                while (in.pos < end) list.add(in.varint());
            }
            values.put(p.tag().tag(), list);
        }
        return new Entry(from, ident, rawIdent, values, to - from, to - in.pos);
    }

    /** Reads bytes of one entry, failing when they run past the entry's end. */
    private static final class Cursor {
        final ByteBuffer file;
        final int end, number;
        int pos;

        Cursor(ByteBuffer file, int pos, int end, int number) {
            this.file = file;
            this.pos = pos;
            this.end = end;
            this.number = number;
        }

        int need(int n) throws InvalidFileException {
            if (pos + n > end) throw new InvalidFileException("Index entry %d is truncated.".formatted(number));
            return n;
        }

        int u8() throws InvalidFileException {
            need(1);
            return file.get(pos++) & 0xFF;
        }

        /** Forward varint: 7 bits per byte, big-endian; the last byte has the high bit set. */
        long varint() throws InvalidFileException {
            long value = 0;
            for (int i = 0; i < 9; i++) {
                int b = u8();
                value = (value << 7) | (b & 0x7F);
                if ((b & 0x80) != 0) return value;
            }
            throw new InvalidFileException("Index entry %d has an invalid number.".formatted(number));
        }
    }

    private static String ident(ByteBuffer file, int pos, int length, Optional<Ordt> ordt, Charset charset) {
        return ordt.isPresent() ? ordt.get().decode(file, pos, length) : string(file, pos, length, charset);
    }

    private static String string(ByteBuffer file, int pos, int length, Charset charset) {
        byte[] bytes = new byte[length];
        file.get(pos, bytes);
        return new String(bytes, charset);
    }

    private static String fourCC(byte[] bytes) {
        return new String(bytes, java.nio.charset.StandardCharsets.ISO_8859_1);
    }

    private static int u8(ByteBuffer file, int pos) { return file.get(pos) & 0xFF; }

    private static int u16(ByteBuffer file, int pos) {
        return Short.toUnsignedInt(file.duplicate().order(ByteOrder.BIG_ENDIAN).getShort(pos));
    }
}
