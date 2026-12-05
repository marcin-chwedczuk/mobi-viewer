package pl.marcinchwedczuk.mobiviewer.domain.palmdb;

import pl.marcinchwedczuk.mobiviewer.domain.help.HelpCatalog;
import pl.marcinchwedczuk.mobiviewer.domain.io.FieldReader;
import pl.marcinchwedczuk.mobiviewer.domain.io.Formats;
import pl.marcinchwedczuk.mobiviewer.domain.io.InvalidFileException;
import pl.marcinchwedczuk.mobiviewer.domain.structure.Field;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Palm database container: a 78-byte header, a list of 8-byte record entries and the records.
 * MOBI, AZW, AZW3 and PalmDOC files all use this container.
 */
public final class PalmDatabase {
    public static final int HEADER_SIZE = 78;
    public static final int RECORD_ENTRY_SIZE = 8;

    private static final HelpCatalog HELP = HelpCatalog.load(PalmDatabase.class, "PalmDbHeader.help");
    private static final String[] ATTRIBUTE_FLAGS = {
            "Resource database", "Read only", "Dirty AppInfo", "Backup",
            "OK to install newer", "Reset after install", "No copy" };

    private final ByteBuffer file;
    private final String name;
    private final String typeAndCreator;
    private final List<Field> headerFields;
    private final List<RecordEntry> records;

    private PalmDatabase(ByteBuffer file, String name, String typeAndCreator,
                         List<Field> headerFields, List<RecordEntry> records) {
        this.file = file;
        this.name = name;
        this.typeAndCreator = typeAndCreator;
        this.headerFields = headerFields;
        this.records = records;
    }

    public static PalmDatabase parse(ByteBuffer fileBuffer) throws InvalidFileException {
        ByteBuffer file = fileBuffer.slice().order(ByteOrder.BIG_ENDIAN).asReadOnlyBuffer();
        if (file.limit() < HEADER_SIZE) {
            throw new InvalidFileException("Not a PalmDB file: the file has %d bytes, the PalmDB header alone has %d."
                    .formatted(file.limit(), HEADER_SIZE));
        }

        var r = new FieldReader(file, 0, "PalmDB header", HELP);
        String name = Formats.zeroTerminated(
                r.bytes("Name", 32, b -> Formats.quoted(Formats.zeroTerminated(b, Formats.CP1252))), Formats.CP1252);
        r.u16("Attributes", v -> Formats.flags16(v, ATTRIBUTE_FLAGS));
        r.u16("Version", Formats::decimal);
        r.u32("Creation Date", Formats::palmDate);
        r.u32("Modification Date", Formats::palmDate);
        r.u32("Last Backup Date", Formats::palmDate);
        r.u32("Modification Number", Formats::decimal);
        r.u32("App Info Offset", Formats::hex32);
        r.u32("Sort Info Offset", Formats::hex32);
        byte[] type = r.bytes("Type", 4, Formats::fourCC);
        byte[] creator = r.bytes("Creator", 4, Formats::fourCC);
        r.u32("Unique ID Seed", Formats::decimal);
        r.u32("Next Record List ID", Formats::decimal);
        int recordCount = r.u16("Number of Records", Formats::decimal);

        String typeAndCreator = new String(type, StandardCharsets.ISO_8859_1)
                + new String(creator, StandardCharsets.ISO_8859_1);
        return new PalmDatabase(file, name, typeAndCreator, r.fields(), readRecordList(file, recordCount));
    }

    private static List<RecordEntry> readRecordList(ByteBuffer file, int count) throws InvalidFileException {
        long listEnd = HEADER_SIZE + (long) count * RECORD_ENTRY_SIZE;
        if (listEnd > file.limit()) {
            throw new InvalidFileException(
                    "Damaged file: the PalmDB header declares %,d records, but the file ends inside the record list."
                            .formatted(count));
        }

        long[] offsets = new long[count];
        for (int i = 0; i < count; i++) {
            offsets[i] = Integer.toUnsignedLong(file.getInt(HEADER_SIZE + i * RECORD_ENTRY_SIZE));
        }

        List<RecordEntry> records = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            int entryOffset = HEADER_SIZE + i * RECORD_ENTRY_SIZE;
            int attributes = Byte.toUnsignedInt(file.get(entryOffset + 4));
            int uniqueId = (Byte.toUnsignedInt(file.get(entryOffset + 5)) << 16)
                    | Short.toUnsignedInt(file.getShort(entryOffset + 6));

            long offset = offsets[i];
            long end = i + 1 < count ? offsets[i + 1] : file.limit();
            Optional<String> problem = Optional.empty();
            if (offset < listEnd || offset > file.limit()) {
                problem = Optional.of("offset outside of the data area");
            } else if (end < offset || end > file.limit()) {
                problem = Optional.of("next record starts before this one, or outside of the file");
            }
            long size = problem.isPresent() ? 0 : end - offset;
            records.add(new RecordEntry(i, entryOffset, offset, size, attributes, uniqueId, problem));
        }
        return List.copyOf(records);
    }

    /** Zero terminated database name, e.g. {@code Inwazja_jaszczurow}. */
    public String name() { return name; }

    /** E.g. {@code BOOKMOBI}. */
    public String typeAndCreator() { return typeAndCreator; }

    public List<Field> headerFields() { return headerFields; }

    public List<RecordEntry> records() { return records; }

    /** Read-only view of the record's bytes; empty for records with an invalid offset. */
    public ByteBuffer recordData(int index) {
        RecordEntry entry = records.get(index);
        if (entry.problem().isPresent()) return file.slice(0, 0);
        return file.slice((int) entry.offset(), (int) entry.size());
    }

    public long fileSize() { return file.limit(); }

    /** Read-only view of the whole file, absolute offsets. */
    public ByteBuffer file() { return file.duplicate(); }
}
