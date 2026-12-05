package pl.marcinchwedczuk.mobiviewer.domain.mobi;

import java.nio.ByteBuffer;

/** Builds a header record (record 0): PalmDOC header + MOBI header filled with zeros. */
final class HeaderRecordBuilder {
    private int textRecordCount = 1;
    private int fileVersion = 6;
    private int mobiHeaderLength = 0x108;
    private boolean withMobiHeader = true;

    HeaderRecordBuilder textRecordCount(int count) { this.textRecordCount = count; return this; }
    HeaderRecordBuilder fileVersion(int version) { this.fileVersion = version; return this; }
    HeaderRecordBuilder mobiHeaderLength(int length) { this.mobiHeaderLength = length; return this; }
    HeaderRecordBuilder withoutMobiHeader() { this.withMobiHeader = false; return this; }

    byte[] build() {
        ByteBuffer buf = ByteBuffer.allocate(16 + (withMobiHeader ? mobiHeaderLength : 0));
        buf.putShort(0, (short) 2);                       // PalmDOC compression
        buf.putInt(4, textRecordCount * 4096);            // text length
        buf.putShort(8, (short) textRecordCount);
        buf.putShort(10, (short) 4096);
        if (withMobiHeader) {
            buf.put(16, new byte[] { 'M', 'O', 'B', 'I' });
            buf.putInt(20, mobiHeaderLength);
            buf.putInt(24, 2);                            // Mobi type
            buf.putInt(28, 65001);                        // UTF-8
            buf.putInt(36, fileVersion);
            if (mobiHeaderLength >= 0xC8 - 16) buf.putInt(0xC0, 0xFFFF_FFFF); // FDST / first+last content record
            if (mobiHeaderLength >= 0xCC - 16) buf.putInt(0xC8, 3);            // FCIS record
        }
        return buf.array();
    }
}
