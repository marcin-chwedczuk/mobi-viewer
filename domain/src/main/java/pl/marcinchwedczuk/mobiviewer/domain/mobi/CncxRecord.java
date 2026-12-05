package pl.marcinchwedczuk.mobiviewer.domain.mobi;

import pl.marcinchwedczuk.mobiviewer.domain.io.Formats;
import pl.marcinchwedczuk.mobiviewer.domain.io.InvalidFileException;
import pl.marcinchwedczuk.mobiviewer.domain.structure.TableContent;

import java.nio.ByteBuffer;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.List;

/**
 * CNCX record: strings used by index entries (labels, selectors, titles). Each string is a forward
 * varint length followed by the bytes. Entries refer to a string by its key:
 * {@code CNCX record number * 0x10000 + offset in the record}. The record ends with zero padding.
 */
public record CncxRecord(int number, List<Entry> strings, int padding) {
    public record Entry(int offset, long key, int length, String text) { }

    public CncxRecord {
        strings = List.copyOf(strings);
    }

    /** @param number position of this record among the CNCX records of its index, from 0 */
    public static CncxRecord parse(ByteBuffer file, int start, int end, int number, Charset charset)
            throws InvalidFileException {
        List<Entry> strings = new ArrayList<>();
        int pos = start;
        while (pos < end && !onlyZerosFrom(file, pos, end)) {
            int offset = pos - start;
            long length = 0;
            int b;
            do {
                if (pos >= end || pos - start - offset > 4) throw invalid(start, offset);
                b = file.get(pos++) & 0xFF;
                length = (length << 7) | (b & 0x7F);
            } while ((b & 0x80) == 0);
            if (pos + length > end) throw invalid(start, offset);
            byte[] bytes = new byte[(int) length];
            file.get(pos, bytes);
            pos += (int) length;
            strings.add(new Entry(offset, number * 0x10000L + offset, (int) length, new String(bytes, charset)));
        }
        return new CncxRecord(number, strings, end - pos);
    }

    private static boolean onlyZerosFrom(ByteBuffer file, int pos, int end) {
        for (int i = pos; i < end; i++) {
            if (file.get(i) != 0) return false;
        }
        return true;
    }

    private static InvalidFileException invalid(int start, int offset) {
        return new InvalidFileException("CNCX record at 0x%08X: the string at offset %d runs past the end of the record."
                .formatted(start, offset));
    }

    public TableContent table() {
        List<List<String>> rows = new ArrayList<>();
        for (Entry e : strings) {
            rows.add(List.of(Integer.toString(e.offset()), Long.toString(e.key()), Integer.toString(e.length()),
                    Formats.quoted(e.text())));
        }
        return new TableContent(List.of("Offset", "Key", "Length", "Text"), rows);
    }
}
