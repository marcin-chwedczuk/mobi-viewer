package pl.marcinchwedczuk.mobiviewer.domain.palmdb;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Builds small PalmDB files for tests. */
public final class PalmDbBuilder {
    private String name = "Test_Book";
    private String typeAndCreator = "BOOKMOBI";
    private int creationDate = 0x6904_2A1C;
    private final List<byte[]> records = new ArrayList<>();
    private Integer declaredRecordCount;

    public PalmDbBuilder name(String name) { this.name = name; return this; }
    public PalmDbBuilder typeAndCreator(String tc) { this.typeAndCreator = tc; return this; }
    public PalmDbBuilder creationDate(int seconds) { this.creationDate = seconds; return this; }
    public PalmDbBuilder record(byte[] data) { records.add(data); return this; }
    public PalmDbBuilder record(String ascii) { return record(ascii.getBytes(StandardCharsets.ISO_8859_1)); }
    public PalmDbBuilder declaredRecordCount(int count) { this.declaredRecordCount = count; return this; }

    public ByteBuffer build() {
        int dataStart = PalmDatabase.HEADER_SIZE + records.size() * PalmDatabase.RECORD_ENTRY_SIZE + 2;
        int size = dataStart + records.stream().mapToInt(r -> r.length).sum();
        ByteBuffer buf = ByteBuffer.allocate(size);

        byte[] nameBytes = name.getBytes(StandardCharsets.ISO_8859_1);
        buf.put(nameBytes, 0, Math.min(31, nameBytes.length));
        buf.position(32);
        buf.putShort((short) 0);            // attributes
        buf.putShort((short) 0);            // version
        buf.putInt(creationDate);
        buf.putInt(creationDate);           // modification
        buf.putInt(0);                      // backup
        buf.putInt(0);                      // modification number
        buf.putInt(0);                      // app info
        buf.putInt(0);                      // sort info
        buf.put(typeAndCreator.getBytes(StandardCharsets.ISO_8859_1));
        buf.putInt(Math.max(0, 2 * records.size() - 1));
        buf.putInt(0);
        buf.putShort((short) (declaredRecordCount != null ? declaredRecordCount : records.size()));

        int offset = dataStart;
        for (int i = 0; i < records.size(); i++) {
            buf.putInt(offset);
            buf.put((byte) 0);              // attributes
            buf.put((byte) 0);              // unique ID, 3 bytes
            buf.putShort((short) (2 * i));
            offset += records.get(i).length;
        }
        buf.putShort((short) 0);            // gap
        records.forEach(buf::put);
        return buf.flip();
    }
}
