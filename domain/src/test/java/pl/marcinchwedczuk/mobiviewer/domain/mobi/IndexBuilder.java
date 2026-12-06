package pl.marcinchwedczuk.mobiviewer.domain.mobi;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Builds the records of an INDX index: primary record, data records and one CNCX record. */
final class IndexBuilder {
    /** NCX-like tags: 1-4 with one value each, all in one control byte. */
    static final int[][] NCX_TAGS = { { 1, 1, 0x01, 0 }, { 2, 1, 0x02, 0 }, { 3, 1, 0x04, 0 }, { 4, 1, 0x08, 0 }, { 0, 0, 0, 1 } };

    private int[][] tags = NCX_TAGS;
    private final List<List<byte[]>> records = new ArrayList<>();
    private final List<List<String>> idents = new ArrayList<>();
    private final List<String> strings = new ArrayList<>();
    private Integer totalCount;
    /** Dictionary mode: index name, ORDT2 characters (names are then 16-bit codes) and data after the tables. */
    private String name = "";
    private int[] ordt;
    private byte[] trailer = new byte[0];

    IndexBuilder tags(int[][] tags) { this.tags = tags; return this; }

    /**
     * Makes a dictionary index: the name follows the 192-byte header, and entry names are encoded with
     * ORDT tables holding {@code characters} (codes for characters not in it are their Unicode values).
     */
    IndexBuilder dictionary(String name, int... characters) {
        this.name = name;
        this.ordt = characters;
        return this;
    }

    /** Bytes after the ORDT tables, e.g. an SPL1 section. */
    IndexBuilder trailer(byte[] bytes) { this.trailer = bytes; return this; }

    /** No text encoding in the header (0xFFFFFFFF) and entry names as 16-bit character codes. */
    IndexBuilder sixteenBitNames() { this.sixteenBit = true; return this; }
    private boolean sixteenBit;
    IndexBuilder totalCount(int count) { this.totalCount = count; return this; }

    /** Starts a new data record; entries added next go into it. */
    IndexBuilder record() {
        records.add(new ArrayList<>());
        idents.add(new ArrayList<>());
        return this;
    }

    /** An entry with one control byte followed by the given (already encoded) values. */
    IndexBuilder entry(String ident, int control, long... values) {
        var out = new ByteArrayOutputStream();
        byte[] encoded = encodeIdent(ident);
        out.write(encoded.length);
        out.writeBytes(encoded);
        out.write(control);
        for (long v : values) out.writeBytes(varint(v));
        return rawEntry(ident, out.toByteArray());
    }

    IndexBuilder rawEntry(String ident, byte[] bytes) {
        records.getLast().add(bytes);
        idents.getLast().add(ident);
        return this;
    }

    IndexBuilder string(String s) { strings.add(s); return this; }

    /** Offset (key) the next {@link #string} will have. */
    int nextStringKey() {
        int key = 0;
        for (String s : strings) key += varint(s.getBytes(StandardCharsets.UTF_8).length).length + s.getBytes(StandardCharsets.UTF_8).length;
        return key;
    }

    private byte[] encodeIdent(String ident) {
        if (sixteenBit) return ident.getBytes(StandardCharsets.UTF_16BE);
        if (ordt == null) return ident.getBytes(StandardCharsets.UTF_8);
        var out = ByteBuffer.allocate(2 * ident.length());
        for (char c : ident.toCharArray()) {
            int code = c;
            for (int i = 0; i < ordt.length; i++) {
                if (ordt[i] == c) { code = i; break; }
            }
            out.putShort((short) code);
        }
        return out.array();
    }

    static byte[] varint(long value) {
        var groups = new ArrayList<Integer>();
        do {
            groups.addFirst((int) (value & 0x7F));
            value >>>= 7;
        } while (value != 0);
        byte[] out = new byte[groups.size()];
        for (int i = 0; i < out.length; i++) out[i] = (byte) (int) groups.get(i);
        out[out.length - 1] |= (byte) 0x80;
        return out;
    }

    byte[] primary() {
        int controlBytes = 0;
        var tagx = new ByteArrayOutputStream();
        for (int[] t : tags) {
            for (int b : t) tagx.write(b);
            controlBytes += t[3];
        }
        var body = new ByteArrayOutputStream();
        body.writeBytes(ByteBuffer.allocate(12).put("TAGX".getBytes()).putInt(12 + tagx.size()).putInt(controlBytes).array());
        body.writeBytes(tagx.toByteArray());
        int headerLength = 192 + name.length();
        List<Integer> offsets = new ArrayList<>();
        for (List<String> ids : idents) {
            offsets.add(headerLength + body.size());
            byte[] last = encodeIdent(ids.isEmpty() ? "" : ids.getLast());
            body.write(last.length);
            body.writeBytes(last);
            body.writeBytes(ByteBuffer.allocate(2).putShort((short) ids.size()).array());
        }
        int total = totalCount != null ? totalCount : idents.stream().mapToInt(List::size).sum();
        byte[] record = assemble(0, records.size(), sixteenBit ? 0xFFFF_FFFF : ordt == null ? 65001 : 65002, total, strings.isEmpty() ? 0 : 1,
                name, body, offsets);
        if (ordt == null) return record;

        // ORDT1 and ORDT2 follow IDXT; their offsets and size go into the header.
        var out = new ByteArrayOutputStream();
        out.writeBytes(record);
        int ordt1 = out.size();
        out.writeBytes("ORDT".getBytes());
        for (int i = 0; i < ordt.length; i++) out.writeBytes(ByteBuffer.allocate(2).putShort((short) (10 * i)).array());
        while (out.size() % 4 != 0) out.write(0);
        int ordt2 = out.size();
        out.writeBytes("ORDT".getBytes());
        for (int c : ordt) out.writeBytes(ByteBuffer.allocate(2).putShort((short) c).array());
        while (out.size() % 4 != 0) out.write(0);
        out.writeBytes(trailer);
        byte[] bytes = out.toByteArray();
        ByteBuffer.wrap(bytes).putInt(0xA8, ordt.length).putInt(0xAC, ordt1).putInt(0xB0, ordt2);
        return bytes;
    }

    byte[] data(int index) {
        var body = new ByteArrayOutputStream();
        List<Integer> offsets = new ArrayList<>();
        for (byte[] entry : records.get(index)) {
            offsets.add(192 + body.size());
            body.writeBytes(entry);
        }
        return assemble(1, offsets.size(), 0xFFFF_FFFF, 0, 0, "", body, offsets);
    }

    byte[] cncx() {
        var out = new ByteArrayOutputStream();
        for (String s : strings) {
            byte[] bytes = s.getBytes(StandardCharsets.UTF_8);
            out.writeBytes(varint(bytes.length));
            out.writeBytes(bytes);
        }
        while (out.size() % 4 != 0) out.write(0);
        return out.toByteArray();
    }

    /** The header is 192 bytes plus the name; 0xB4 holds the name offset (192 also when there is no name). */
    private static byte[] assemble(int type, int count, int encoding, int total, int cncx, String name,
                                   ByteArrayOutputStream body, List<Integer> offsets) {
        int headerLength = 192 + name.length();
        while ((headerLength + body.size()) % 4 != 0) body.write(0);
        int idxt = headerLength + body.size();
        ByteBuffer header = ByteBuffer.allocate(headerLength);
        header.put("INDX".getBytes()).putInt(headerLength).putInt(0).putInt(type).putInt(type == 0 ? 2 : 0)
                .putInt(idxt).putInt(count).putInt(encoding).putInt(0xFFFF_FFFF).putInt(total)
                .putInt(0).putInt(0).putInt(0).putInt(cncx);
        header.putInt(0xB4, type == 0 ? 192 : 0).putInt(0xB8, name.length());
        header.put(192, name.getBytes(StandardCharsets.US_ASCII));
        var out = new ByteArrayOutputStream();
        out.writeBytes(header.array());
        out.writeBytes(body.toByteArray());
        out.writeBytes("IDXT".getBytes());
        for (int o : offsets) out.writeBytes(ByteBuffer.allocate(2).putShort((short) o).array());
        while (out.size() % 4 != 0) out.write(0);
        return out.toByteArray();
    }
}
