package pl.marcinchwedczuk.mobiviewer.domain.mobi;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

/**
 * Builds a header record (record 0): PalmDOC header + MOBI header filled with zeros,
 * optionally followed by an EXTH header, the full name and padding.
 */
final class HeaderRecordBuilder {
    private int textRecordCount = 1;
    private Integer textLength;
    private int compression = PalmDocHeader.COMPRESSION_PALMDOC;
    private int huffmanOffset, huffmanCount;
    private int fdstRecord = 0xFFFF_FFFF;
    private int ncxIndex = 0xFFFF_FFFF;
    private int orthographicIndex = 0;
    private int inflectionIndex = 0;
    private int indexNames = 0;
    private int fragmentIndex = 0xFFFF_FFFF, skeletonIndex = 0xFFFF_FFFF;
    private int fileVersion = 6;
    private int mobiHeaderLength = 0x108;
    private boolean withMobiHeader = true;
    private int firstImageRecord = -1;
    private final ByteArrayOutputStream exthEntries = new ByteArrayOutputStream();
    private int exthCount = 0;
    private boolean withExth = false;
    private String fullName;
    private int paddingAfterName = 0;

    HeaderRecordBuilder textRecordCount(int count) { this.textRecordCount = count; return this; }
    HeaderRecordBuilder textLength(int length) { this.textLength = length; return this; }
    HeaderRecordBuilder compression(int compression) { this.compression = compression; return this; }
    HeaderRecordBuilder huffman(int offset, int count) { this.huffmanOffset = offset; this.huffmanCount = count; return this; }
    HeaderRecordBuilder fdstRecord(int relativeIndex) { this.fdstRecord = relativeIndex; return this; }
    HeaderRecordBuilder ncxIndex(int relativeIndex) { this.ncxIndex = relativeIndex; return this; }
    HeaderRecordBuilder orthographicIndex(int relativeIndex) { this.orthographicIndex = relativeIndex; return this; }
    HeaderRecordBuilder inflectionIndex(int relativeIndex) { this.inflectionIndex = relativeIndex; return this; }
    HeaderRecordBuilder indexNames(int relativeIndex) { this.indexNames = relativeIndex; return this; }
    HeaderRecordBuilder fragmentIndex(int relativeIndex) { this.fragmentIndex = relativeIndex; return this; }
    HeaderRecordBuilder skeletonIndex(int relativeIndex) { this.skeletonIndex = relativeIndex; return this; }
    HeaderRecordBuilder fileVersion(int version) { this.fileVersion = version; return this; }
    HeaderRecordBuilder mobiHeaderLength(int length) { this.mobiHeaderLength = length; return this; }
    HeaderRecordBuilder withoutMobiHeader() { this.withMobiHeader = false; return this; }
    HeaderRecordBuilder firstImageRecord(int index) { this.firstImageRecord = index; return this; }
    HeaderRecordBuilder fullName(String name, int paddingAfter) {
        this.fullName = name;
        this.paddingAfterName = paddingAfter;
        return this;
    }

    HeaderRecordBuilder exth(int type, byte[] data) {
        withExth = true;
        ByteBuffer entry = ByteBuffer.allocate(8 + data.length).putInt(type).putInt(8 + data.length).put(data);
        exthEntries.writeBytes(entry.array());
        exthCount++;
        return this;
    }

    HeaderRecordBuilder exth(int type, String text) {
        return exth(type, text.getBytes(StandardCharsets.UTF_8));
    }

    HeaderRecordBuilder exthInt(int type, int value) {
        return exth(type, ByteBuffer.allocate(4).putInt(value).array());
    }

    byte[] build() {
        var out = new ByteArrayOutputStream();
        ByteBuffer head = ByteBuffer.allocate(16 + (withMobiHeader ? mobiHeaderLength : 0));
        head.putShort(0, (short) compression);
        head.putInt(4, textLength != null ? textLength : textRecordCount * 4096);
        head.putShort(8, (short) textRecordCount);
        head.putShort(10, (short) 4096);
        if (withMobiHeader) {
            head.put(16, new byte[] { 'M', 'O', 'B', 'I' });
            head.putInt(20, mobiHeaderLength);
            head.putInt(24, 2);                           // Mobi type
            head.putInt(28, 65001);                       // UTF-8
            head.putInt(36, fileVersion);
            head.putInt(0x28, orthographicIndex).putInt(0x2C, inflectionIndex).putInt(0x30, indexNames);
            if (mobiHeaderLength >= 0x70 - 16) head.putInt(0x6C, firstImageRecord);
            if (mobiHeaderLength >= 0x84 - 16) head.putInt(0x80, withExth ? 0x50 : 0);
            if (mobiHeaderLength >= 0x78 - 16) head.putInt(0x70, huffmanOffset).putInt(0x74, huffmanCount);
            if (mobiHeaderLength >= 0xC8 - 16) head.putInt(0xC0, fdstRecord); // FDST / first+last content record
            if (mobiHeaderLength >= 0xCC - 16) head.putInt(0xC8, 3);            // FCIS record
            if (mobiHeaderLength >= 0xF8 - 16) head.putInt(0xF4, ncxIndex);
            if (mobiHeaderLength >= 0x108 - 16 && fileVersion >= 8) head.putInt(0xF8, fragmentIndex).putInt(0xFC, skeletonIndex);
        }
        out.writeBytes(head.array());

        if (withExth) {
            int length = 12 + exthEntries.size();
            out.writeBytes(ByteBuffer.allocate(12).put("EXTH".getBytes(StandardCharsets.US_ASCII))
                    .putInt(length).putInt(exthCount).array());
            out.writeBytes(exthEntries.toByteArray());
            out.writeBytes(new byte[(4 - length % 4) % 4]); // padding
        }

        if (fullName != null) {
            byte[] name = fullName.getBytes(StandardCharsets.UTF_8);
            byte[] record = out.toByteArray();
            ByteBuffer.wrap(record).putInt(0x54, record.length).putInt(0x58, name.length);
            out.reset();
            out.writeBytes(record);
            out.writeBytes(name);
            out.writeBytes(new byte[paddingAfterName]);
        }
        return out.toByteArray();
    }
}
