package pl.marcinchwedczuk.mobiviewer.domain.mobi;

import pl.marcinchwedczuk.mobiviewer.domain.io.Formats;
import pl.marcinchwedczuk.mobiviewer.domain.io.InvalidFileException;
import pl.marcinchwedczuk.mobiviewer.domain.palmdb.PalmDatabase;
import pl.marcinchwedczuk.mobiviewer.domain.palmdb.RecordEntry;
import pl.marcinchwedczuk.mobiviewer.domain.structure.*;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Builds the structure tree of a MOBI / AZW / AZW3 file.
 * <p>
 * A file contains one section (MOBI 6 or KF8), or two sections separated by a BOUNDARY record
 * (joint MOBI 6 + KF8 files made by KindleGen and calibre). Each section starts with a header
 * record (PalmDOC header + MOBI header + ...) followed by its text records.
 */
public final class MobiStructureLoader implements StructureLoader {
    private static final Set<RecordKind> IMAGES = EnumSet.of(RecordKind.JPEG, RecordKind.PNG, RecordKind.GIF, RecordKind.BMP);

    @Override
    public StructureNode load(Path file) throws IOException {
        return build(file.getFileName().toString(), ByteBuffer.wrap(Files.readAllBytes(file)));
    }

    public static StructureNode build(String fileName, ByteBuffer file) throws InvalidFileException {
        PalmDatabase db = PalmDatabase.parse(file);
        int count = db.records().size();

        String[] labels = new String[count];
        RecordKind[] kinds = new RecordKind[count];
        for (int i = 0; i < count; i++) {
            kinds[i] = RecordKind.detect(i, db.recordData(i));
            labels[i] = kinds[i].label();
        }

        // Sections: [0, boundary) and (boundary, count), or a single [0, count).
        int boundary = findBoundary(kinds);
        List<Section> sections = new ArrayList<>();
        if (count > 0) {
            sections.add(Section.parse(db, 0, boundary >= 0 ? boundary : count, labels));
            if (boundary >= 0) sections.add(Section.parse(db, boundary + 1, count, labels));
        }

        List<StructureNode> children = new ArrayList<>();
        children.add(StructureNode.leaf("PalmDB Header", new HeaderContent(db.headerFields())));
        children.add(StructureNode.leaf("Record List (%,d)".formatted(count), recordList(db, labels)));
        for (int i = 0; i < sections.size(); i++) {
            if (i == 1) children.add(recordNode(db, boundary, labels[boundary]));
            children.add(sections.get(i).toNode(db, kinds, labels));
        }
        return StructureNode.group(fileName, children);
    }

    /** Index of a BOUNDARY record directly followed by a header record, or -1. */
    private static int findBoundary(RecordKind[] kinds) {
        for (int i = 1; i + 1 < kinds.length; i++) {
            if (kinds[i] == RecordKind.BOUNDARY && kinds[i + 1] == RecordKind.MOBI_HEADERS) return i;
        }
        return -1;
    }

    /**
     * Records {@code [start, end)} of one book part.
     *
     * @param error set when the headers could not be parsed
     */
    private record Section(int start, int end, Optional<PalmDocHeader> palmDoc, Optional<MobiHeader> mobi,
                           Optional<String> error) {
        static Section parse(PalmDatabase db, int start, int end, String[] labels) {
            RecordEntry headerRecord = db.records().get(start);
            if (headerRecord.problem().isPresent()) {
                return new Section(start, end, Optional.empty(), Optional.empty(),
                        Optional.of("The header record has an invalid offset."));
            }
            int recordStart = (int) headerRecord.offset();
            int recordEnd = (int) (headerRecord.offset() + headerRecord.size());

            PalmDocHeader palmDoc;
            try {
                palmDoc = PalmDocHeader.parse(db.file(), recordStart, recordEnd);
            } catch (InvalidFileException e) {
                return new Section(start, end, Optional.empty(), Optional.empty(), Optional.of(e.getMessage()));
            }
            int lastText = (int) Math.min(end - 1L, (long) start + palmDoc.textRecordCount());
            for (int i = start + 1; i <= lastText; i++) labels[i] = "Text";

            if (!hasMobiMagic(db, start)) {
                return new Section(start, end, Optional.of(palmDoc), Optional.empty(), Optional.empty()); // PalmDOC
            }
            try {
                MobiHeader mobi = MobiHeader.parse(db.file(), recordStart, recordEnd, start);
                return new Section(start, end, Optional.of(palmDoc), Optional.of(mobi), Optional.empty());
            } catch (InvalidFileException e) {
                return new Section(start, end, Optional.of(palmDoc), Optional.empty(), Optional.of(e.getMessage()));
            }
        }

        private static boolean hasMobiMagic(PalmDatabase db, int index) {
            ByteBuffer data = db.recordData(index);
            return data.remaining() >= MobiHeader.OFFSET + 4 && data.getInt(MobiHeader.OFFSET) == 0x4D4F4249; // "MOBI"
        }

        int textRecordCount() {
            return palmDoc.map(p -> (int) Math.min(p.textRecordCount(), end - start - 1L)).orElse(0);
        }

        String title() {
            if (mobi.isEmpty()) return palmDoc.isPresent() && error.isEmpty() ? "PalmDOC" : "Book";
            return mobi.get().isKf8() ? "KF8" : "MOBI " + mobi.get().fileVersion();
        }

        StructureNode toNode(PalmDatabase db, RecordKind[] kinds, String[] labels) {
            List<StructureNode> children = new ArrayList<>();
            children.add(headerRecordNode(db));

            int textCount = textRecordCount();
            if (textCount > 0) {
                List<StructureNode> text = new ArrayList<>();
                for (int i = start + 1; i <= start + textCount; i++) text.add(recordNode(db, i, labels[i]));
                children.add(StructureNode.group("Text Records (%,d)".formatted(textCount), text));
            }

            List<StructureNode> images = new ArrayList<>();
            List<StructureNode> others = new ArrayList<>();
            for (int i = start + 1 + textCount; i < end; i++) {
                (IMAGES.contains(kinds[i]) ? images : others).add(recordNode(db, i, labels[i]));
            }
            if (!images.isEmpty()) children.add(StructureNode.group("Images (%,d)".formatted(images.size()), images));
            children.addAll(others);

            return StructureNode.group(title(), children);
        }

        private StructureNode headerRecordNode(PalmDatabase db) {
            List<StructureNode> headers = new ArrayList<>();
            palmDoc.ifPresent(p -> headers.add(StructureNode.leaf("PalmDOC Header", new HeaderContent(p.fields()))));
            mobi.ifPresent(m -> headers.add(StructureNode.leaf("MOBI Header", new HeaderContent(m.fields()))));
            error.ifPresent(e -> headers.add(StructureNode.leaf("Error", new EmptyContent("Cannot parse headers: " + e))));

            StructureNode raw = recordNode(db, start, "");
            return new StructureNode("Record " + start, raw.content(), headers);
        }
    }

    private static StructureNode recordNode(PalmDatabase db, int index, String label) {
        RecordEntry e = db.records().get(index);
        String title = "Record " + index + (label.isEmpty() || label.equals(RecordKind.UNKNOWN.label()) ? "" : " — " + label);
        NodeContent content = e.problem().isPresent()
                ? new EmptyContent("Record %d has an invalid offset (%s).".formatted(index, e.problem().get()))
                : new BinaryContent(e.offset(), db.recordData(index));
        return StructureNode.leaf(title, content);
    }

    private static TableContent recordList(PalmDatabase db, String[] labels) {
        List<List<String>> rows = new ArrayList<>();
        for (RecordEntry e : db.records()) {
            rows.add(List.of(
                    Integer.toString(e.index()),
                    Formats.hex32(e.offset()),
                    Formats.decimal(e.size()),
                    Formats.hex8(e.attributes()),
                    Integer.toString(e.uniqueId()),
                    e.problem().map(p -> "INVALID: " + p).orElse(labels[e.index()])));
        }
        return new TableContent(List.of("#", "Offset", "Size", "Attributes", "Unique ID", "Content"), rows);
    }
}
