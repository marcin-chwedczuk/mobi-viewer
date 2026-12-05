package pl.marcinchwedczuk.mobiviewer.domain.mobi;

import pl.marcinchwedczuk.mobiviewer.domain.io.Formats;
import pl.marcinchwedczuk.mobiviewer.domain.io.InvalidFileException;
import pl.marcinchwedczuk.mobiviewer.domain.palmdb.PalmDatabase;
import pl.marcinchwedczuk.mobiviewer.domain.palmdb.RecordEntry;
import pl.marcinchwedczuk.mobiviewer.domain.structure.*;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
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
            sections.add(Section.parse(db, 0, boundary >= 0 ? boundary : count, labels, kinds));
            if (boundary >= 0) sections.add(Section.parse(db, boundary + 1, count, labels, kinds));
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
     * Records {@code [start, end)} of one book part, with the headers parsed from its header record.
     *
     * @param errors problems found while parsing the headers, shown in the tree
     */
    private record Section(int start, int end, Optional<PalmDocHeader> palmDoc, Optional<MobiHeader> mobi,
                           Optional<ExthHeader> exth, Optional<FullName> fullName, List<String> errors) {
        static Section parse(PalmDatabase db, int start, int end, String[] labels, RecordKind[] kinds) {
            var b = new Builder();
            RecordEntry headerRecord = db.records().get(start);
            if (headerRecord.problem().isPresent()) {
                b.errors.add("The header record has an invalid offset.");
                return b.build(start, end);
            }
            int recordStart = (int) headerRecord.offset();
            int recordEnd = (int) (headerRecord.offset() + headerRecord.size());
            ByteBuffer file = db.file();

            try {
                b.palmDoc = Optional.of(PalmDocHeader.parse(file, recordStart, recordEnd));
                int lastText = (int) Math.min(end - 1L, (long) start + b.palmDoc.get().textRecordCount());
                for (int i = start + 1; i <= lastText; i++) labels[i] = "Text";

                if (!hasMobiMagic(db, start)) return b.build(start, end); // plain PalmDOC

                MobiHeader mobi = MobiHeader.parse(file, recordStart, recordEnd, start);
                b.mobi = Optional.of(mobi);
                int position = mobi.end();

                if (mobi.hasExth()) {
                    var context = new ExthHeader.Context(TextEncoding.charset(mobi.textEncoding()),
                            mobi.firstImageRecord(), start, db.records().size());
                    ExthHeader exth = ExthHeader.parse(file, position, recordEnd, context);
                    b.exth = Optional.of(exth);
                    position = exth.end();
                    exth.coverRecord(context).ifPresent(i -> markImage(labels, kinds, (int) i, "cover"));
                    exth.thumbnailRecord(context).ifPresent(i -> markImage(labels, kinds, (int) i, "thumbnail"));
                }

                b.fullName = Optional.of(FullName.parse(file, position, recordStart, recordEnd, mobi));
            } catch (InvalidFileException e) {
                b.errors.add(e.getMessage());
            }
            return b.build(start, end);
        }

        private static final class Builder {
            Optional<PalmDocHeader> palmDoc = Optional.empty();
            Optional<MobiHeader> mobi = Optional.empty();
            Optional<ExthHeader> exth = Optional.empty();
            Optional<FullName> fullName = Optional.empty();
            final List<String> errors = new ArrayList<>();

            Section build(int start, int end) {
                return new Section(start, end, palmDoc, mobi, exth, fullName, List.copyOf(errors));
            }
        }

        private static void markImage(String[] labels, RecordKind[] kinds, int index, String role) {
            if (IMAGES.contains(kinds[index])) labels[index] = kinds[index].label() + " (" + role + ")";
        }

        private static boolean hasMobiMagic(PalmDatabase db, int index) {
            ByteBuffer data = db.recordData(index);
            return data.remaining() >= MobiHeader.OFFSET + 4 && data.getInt(MobiHeader.OFFSET) == 0x4D4F4249; // "MOBI"
        }

        int textRecordCount() {
            return palmDoc.map(p -> (int) Math.min(p.textRecordCount(), end - start - 1L)).orElse(0);
        }

        String title() {
            if (mobi.isEmpty()) return palmDoc.isPresent() && errors.isEmpty() ? "PalmDOC" : "Book";
            return mobi.get().isKf8() ? "KF8" : "MOBI " + mobi.get().fileVersion();
        }

        StructureNode toNode(PalmDatabase db, RecordKind[] kinds, String[] labels) {
            List<StructureNode> children = new ArrayList<>();
            children.add(headerRecordNode(db));

            int textCount = textRecordCount();
            if (textCount > 0) children.add(textRecordsNode(db, textCount, labels));

            List<StructureNode> images = new ArrayList<>();
            List<StructureNode> others = new ArrayList<>();
            for (int i = start + 1 + textCount; i < end; i++) {
                (IMAGES.contains(kinds[i]) ? images : others).add(recordNode(db, i, labels[i]));
            }
            if (!images.isEmpty()) children.add(StructureNode.group("Images (%,d)".formatted(images.size()), images));
            children.addAll(others);

            return StructureNode.group(title(), children);
        }

        private StructureNode textRecordsNode(PalmDatabase db, int textCount, String[] labels) {
            BookText bookText = BookText.read(db, start + 1, textCount, palmDoc.orElseThrow(), mobi);
            Charset charset = TextEncoding.charset(mobi.map(MobiHeader::textEncoding).orElse(MobiHeader.ENCODING_CP1252));
            Optional<String> unsupported = BookText.unsupported(palmDoc.get());

            List<StructureNode> children = new ArrayList<>();
            NodeContent text = bookText.text()
                    .<NodeContent>map(bytes -> new TextContent(new String(bytes, charset), TextLanguage.HTML))
                    .orElseGet(() -> new EmptyContent(unsupported.orElse(
                            "The book text is not available, some text records could not be decompressed.")));
            children.add(StructureNode.leaf("Book Text", text));
            for (String problem : bookText.problems()) children.add(StructureNode.leaf("Error", new EmptyContent(problem)));

            for (BookText.Part part : bookText.records()) {
                StructureNode raw = recordNode(db, part.index(), labels[part.index()]);
                List<StructureNode> parts = new ArrayList<>();
                part.layout().ifPresent(l -> parts.add(StructureNode.leaf("Record Layout", new HeaderContent(l.fields()))));
                part.decompressed().ifPresent(bytes -> parts.add(StructureNode.leaf("Decompressed Text",
                        new TextContent(recordText(bytes, part.layout().orElseThrow(), charset), TextLanguage.HTML))));
                part.problem().ifPresent(p -> parts.add(unsupported.isPresent() && part.layout().isPresent()
                        ? StructureNode.leaf("Decompressed Text", new EmptyContent(p))
                        : StructureNode.leaf("Error", new EmptyContent(p))));
                children.add(new StructureNode(raw.title(), raw.content(), parts));
            }
            return StructureNode.group("Text Records (%,d)".formatted(textCount), children);
        }

        /**
         * Text of a single record. For UTF-8 the record is decoded together with its multibyte overlap,
         * and continuation bytes at its start (the end of a character from the previous record) are skipped,
         * so the record shows no broken characters at its edges.
         */
        private static String recordText(byte[] decompressed, TextRecord layout, Charset charset) {
            if (!charset.equals(StandardCharsets.UTF_8)) return new String(decompressed, charset);
            int skip = 0;
            while (skip < decompressed.length && skip < 3 && (decompressed[skip] & 0xC0) == 0x80) skip++;
            ByteBuffer overlap = layout.multibyteOverlap();
            byte[] bytes = new byte[decompressed.length - skip + overlap.remaining()];
            System.arraycopy(decompressed, skip, bytes, 0, decompressed.length - skip);
            overlap.get(overlap.position(), bytes, decompressed.length - skip, overlap.remaining());
            return new String(bytes, charset);
        }

        private StructureNode headerRecordNode(PalmDatabase db) {
            List<StructureNode> headers = new ArrayList<>();
            palmDoc.ifPresent(p -> headers.add(StructureNode.leaf("PalmDOC Header", new HeaderContent(p.fields()))));
            mobi.ifPresent(m -> headers.add(StructureNode.leaf("MOBI Header", new HeaderContent(m.fields()))));
            exth.ifPresent(e -> headers.add(StructureNode.leaf("EXTH Header", new HeaderContent(e.fields()))));
            fullName.filter(f -> !f.fields().isEmpty())
                    .ifPresent(f -> headers.add(StructureNode.leaf("Full Name", new HeaderContent(f.fields()))));
            for (String e : errors) headers.add(StructureNode.leaf("Error", new EmptyContent("Cannot parse headers: " + e)));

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
