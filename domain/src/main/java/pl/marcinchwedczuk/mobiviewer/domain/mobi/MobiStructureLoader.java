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
import java.util.OptionalInt;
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
            if (i == 1) children.add(detailedRecordNode(db, boundary, labels[boundary], kinds[boundary], RecordDetails.Context.NONE));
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
                           Optional<ExthHeader> exth, Optional<FullName> fullName, List<MobiIndex> indexes,
                           List<String> errors) {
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
                b.indexes.addAll(readIndexes(db, start, end, mobi, kinds, b.errors));
                for (MobiIndex index : b.indexes) {
                    index.parts().forEach(p -> labels[p.index()] = p.label());
                }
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
            final List<MobiIndex> indexes = new ArrayList<>();
            final List<String> errors = new ArrayList<>();

            Section build(int start, int end) {
                return new Section(start, end, palmDoc, mobi, exth, fullName, List.copyOf(indexes), List.copyOf(errors));
            }
        }

        /**
         * Indexes the MOBI header points to. Orthographic and inflection indexes (dictionaries) are read
         * only when they point to an INDX record not used by another index.
         */
        private static List<MobiIndex> readIndexes(PalmDatabase db, int start, int end, MobiHeader mobi,
                                                   RecordKind[] kinds, List<String> errors) {
            Charset charset = TextEncoding.charset(mobi.textEncoding());
            List<MobiIndex> indexes = new ArrayList<>();
            for (String name : MobiHeader.INDEX_FIELDS) {
                Long relative = mobi.indexes().get(name);
                if (relative == null || relative == 0) continue; // 0 would be the header record: no index
                boolean dictionary = !MobiHeader.BOOK_INDEX_FIELDS.contains(name);
                long first = start + relative;
                if (first <= start || first >= end) {
                    if (!dictionary) errors.add("%s points to record %d, outside of the book part.".formatted(name, first));
                    continue;
                }
                int index = (int) first;
                if (indexes.stream().anyMatch(i -> i.contains(index))) continue;
                if (dictionary && kinds[index] != RecordKind.INDX) continue;
                indexes.add(MobiIndex.read(db, name, index, end, charset));
            }
            readUnreferencedIndexes(db, start, end, kinds, charset, indexes);
            indexes.sort(java.util.Comparator.comparingInt(MobiIndex::firstRecord));
            return indexes;
        }

        /**
         * Dictionaries can hold indexes no header field points to. A primary INDX record (one with a TAGX
         * section) that is not part of another index is read as an index; when it declares no text
         * encoding, its entry names are read as 16-bit character codes.
         */
        private static void readUnreferencedIndexes(PalmDatabase db, int start, int end, RecordKind[] kinds,
                                                    Charset charset, List<MobiIndex> indexes) {
            if (indexes.isEmpty()) return;
            for (int index = start + 1; index < end; index++) {
                int i = index;
                if (kinds[i] != RecordKind.INDX || indexes.stream().anyMatch(x -> x.contains(i)) || !isPrimaryIndx(db, i)) {
                    continue;
                }
                MobiIndex found = MobiIndex.read(db, "Unreferenced Index", i, end, charset, true);
                indexes.add(found);
                index = found.firstRecord() + found.recordCount() - 1;
            }
        }

        /** Index type 0 and a TAGX section right after the header. */
        private static boolean isPrimaryIndx(PalmDatabase db, int index) {
            RecordEntry e = db.records().get(index);
            if (e.problem().isPresent() || e.size() < 196) return false;
            ByteBuffer file = db.file();
            int at = (int) e.offset();
            long headerLength = Integer.toUnsignedLong(file.getInt(at + 4));
            return file.getInt(at + 12) == 0 && headerLength + 4 <= e.size()
                    && file.getInt(at + (int) headerLength) == 0x54414758; // "TAGX"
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

            Optional<HuffCdicDictionary> dictionary = mobi.flatMap(m -> HuffCdicDictionary.read(db, m, start, end));

            int textCount = textRecordCount();
            Charset charset = TextEncoding.charset(mobi.map(MobiHeader::textEncoding).orElse(MobiHeader.ENCODING_CP1252));
            Optional<String> unsupported = textCount > 0 ? unavailable(dictionary) : Optional.empty();
            Optional<BookText> bookText = textCount == 0 ? Optional.empty() : Optional.of(BookText.read(
                    db, start + 1, textCount, palmDoc.orElseThrow(), mobi.map(MobiHeader::extraDataFlags).orElse(0L),
                    expectedTextLength(db), decompressor(dictionary), unsupported));
            boolean kf8 = mobi.isPresent() && mobi.get().isKf8();
            bookText.ifPresent(t -> children.add(textRecordsNode(db, textCount, labels, t, unsupported, charset, kf8)));
            bookText.flatMap(BookText::text).flatMap(text -> partsNode(db, text, charset)).ifPresent(children::add);
            var context = new RecordDetails.Context(palmDoc.map(PalmDocHeader::textLength).orElse(-1L),
                    bookText.flatMap(BookText::text), charset);

            List<StructureNode> images = new ArrayList<>();
            List<StructureNode> others = new ArrayList<>();
            for (int i = start + 1 + textCount; i < end; i++) {
                if (dictionary.isPresent() && dictionary.get().contains(i)) continue;
                int record = i;
                if (indexes.stream().anyMatch(index -> index.contains(record))) continue;
                (IMAGES.contains(kinds[i]) ? images : others).add(detailedRecordNode(db, i, labels[i], kinds[i], context));
            }
            dictionary.ifPresent(d -> children.add(dictionaryNode(db, d, labels)));
            Optional<MobiIndex> inflections = indexes.stream()
                    .filter(i -> i.kind() == IndexKind.INFLECTION || i.kind() == IndexKind.INFLECTION_ENDINGS).findFirst();
            Optional<MobiIndex> headwords = indexes.stream().filter(i -> i.kind() == IndexKind.ORTHOGRAPHIC).findFirst();
            indexes.forEach(index -> children.add(indexNode(db, index, labels, inflections, headwords)));
            if (!images.isEmpty()) children.add(StructureNode.group("Images (%,d)".formatted(images.size()), images));
            children.addAll(others);

            return StructureNode.group(title(), children);
        }

        /**
         * In KF8 the text holds the HTML (flow 0) followed by CSS and SVG flows. KindleGen writes only the
         * length of flow 0 as PalmDOC Text Length, calibre the length of the whole text. The whole text ends
         * where the last flow in the FDST record ends, so that is checked when there is an FDST record.
         */
        private BookText.ExpectedLength expectedTextLength(PalmDatabase db) {
            return fdst(db).filter(f -> !f.flows().isEmpty())
                    .map(f -> new BookText.ExpectedLength(f.flows().getLast().end(), "FDST record"))
                    .orElseGet(() -> new BookText.ExpectedLength(palmDoc.orElseThrow().textLength(), "PalmDOC header"));
        }

        /** The KF8 FDST record, when the MOBI header points to a valid one. Problems are shown in its own node. */
        private Optional<FdstRecord> fdst(PalmDatabase db) {
            if (mobi.isEmpty() || !mobi.get().isKf8() || mobi.get().fdstRecord() == MobiHeader.NO_RECORD) {
                return Optional.empty();
            }
            long index = start + mobi.get().fdstRecord();
            if (index >= end || db.records().get((int) index).problem().isPresent()) return Optional.empty();
            RecordEntry entry = db.records().get((int) index);
            try {
                return Optional.of(FdstRecord.parse(db.file(), (int) entry.offset(), (int) (entry.offset() + entry.size())));
            } catch (InvalidFileException e) {
                return Optional.empty();
            }
        }

        /** KF8: the XHTML parts rebuilt from flow 0 with the skeleton and fragment indexes. */
        private Optional<StructureNode> partsNode(PalmDatabase db, byte[] text, Charset charset) {
            Optional<MobiIndex> skeletons = indexes.stream().filter(i -> i.kind() == IndexKind.SKELETON).findFirst();
            Optional<MobiIndex> fragments = indexes.stream().filter(i -> i.kind() == IndexKind.FRAGMENT).findFirst();
            if (skeletons.isEmpty() || fragments.isEmpty()) return Optional.empty();

            // Flow 0 (the HTML) as given by FDST; without FDST the whole text.
            long flow0End = fdst(db).filter(f -> !f.flows().isEmpty()).map(f -> f.flows().getFirst().end()).orElse((long) text.length);
            int flow0Length = (int) Math.min(text.length, flow0End);
            byte[] flow0 = java.util.Arrays.copyOf(text, flow0Length);
            Kf8Parts parts = Kf8Parts.build(skeletons.get(), fragments.get(), flow0, charset);

            List<StructureNode> children = new ArrayList<>();
            children.add(StructureNode.leaf("Part List", parts.table().withHelp(TableHelp.get("Part List"))));
            parts.problems().forEach(p -> children.add(StructureNode.leaf("Error", new EmptyContent(p))));
            for (Kf8Parts.Part part : parts.parts()) {
                String name = "part%04d.html".formatted(part.number());
                children.add(StructureNode.leaf(name, new TextContent(part.html(), TextLanguage.HTML)).withFileName(name));
            }
            return Optional.of(StructureNode.group("XHTML Parts (%,d)".formatted(parts.parts().size()), children));
        }

        /** Why the text cannot be decompressed, if it cannot. */
        private Optional<String> unavailable(Optional<HuffCdicDictionary> dictionary) {
            PalmDocHeader p = palmDoc.orElseThrow();
            if (p.encryption() != 0) return Optional.of("The text is encrypted (DRM) and cannot be shown.");
            return switch (p.compression()) {
                case PalmDocHeader.COMPRESSION_NONE, PalmDocHeader.COMPRESSION_PALMDOC -> Optional.empty();
                case PalmDocHeader.COMPRESSION_HUFF_CDIC -> dictionary.isEmpty()
                        ? Optional.of("The text is HUFF/CDIC compressed, but the MOBI header declares no HUFF/CDIC records.")
                        : dictionary.get().error().map(e -> "The HUFF/CDIC dictionary cannot be read: " + e);
                default -> Optional.of("Unknown compression " + p.compression() + ".");
            };
        }

        private BookText.Decompressor decompressor(Optional<HuffCdicDictionary> dictionary) {
            return switch (palmDoc.orElseThrow().compression()) {
                case PalmDocHeader.COMPRESSION_PALMDOC -> PalmDocCompression::decompress;
                case PalmDocHeader.COMPRESSION_HUFF_CDIC -> dictionary.flatMap(HuffCdicDictionary::decoder)
                        .<BookText.Decompressor>map(d -> d::decompress)
                        .orElse(data -> { throw new IllegalStateException("No HUFF/CDIC decoder"); });
                default -> BookText::copy;
            };
        }

        private StructureNode textRecordsNode(PalmDatabase db, int textCount, String[] labels, BookText bookText,
                                              Optional<String> unsupported, Charset charset, boolean kf8) {

            List<StructureNode> children = new ArrayList<>();
            NodeContent text = bookText.text()
                    .<NodeContent>map(bytes -> new TextContent(new String(bytes, charset), TextLanguage.HTML))
                    .orElseGet(() -> new EmptyContent(unsupported.orElse(
                            "The book text is not available, some text records could not be decompressed.")));
            StructureNode textNode = StructureNode.leaf("Book Text", text);
            // In KF8 the text is all flows together; its files are the XHTML parts and the flows.
            children.add(text instanceof TextContent && !kf8 ? textNode.withFileName("book.html") : textNode);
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
                children.add(raw.withChildren(parts));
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

        private static StructureNode indexNode(PalmDatabase db, MobiIndex index, String[] labels,
                                               Optional<MobiIndex> inflections, Optional<MobiIndex> headwords) {
            List<StructureNode> children = new ArrayList<>();
            if (index.parts().getFirst().indx().isPresent()) {
                children.add(StructureNode.leaf("Entries (%,d)".formatted(index.entries().size()),
                        index.entriesTable(inflections, headwords).withHelp(TableHelp.entries(index.kind()))));
            }
            index.ordt().ifPresent(o -> children.add(StructureNode.leaf(
                    "Character Table (%,d)".formatted(o.characters().size()), o.table().withHelp(TableHelp.get("ORDT")))));
            index.errors().forEach(e -> children.add(StructureNode.leaf("Error", new EmptyContent(e))));
            for (MobiIndex.Part part : index.parts()) {
                StructureNode raw = recordNode(db, part.index(), labels[part.index()]);
                List<StructureNode> parts = new ArrayList<>();
                part.indx().ifPresent(r -> parts.add(StructureNode.leaf("Record Layout", new HeaderContent(r.fields()))));
                part.cncx().ifPresent(c -> parts.add(
                        StructureNode.leaf("Strings (%,d)".formatted(c.strings().size()), c.table().withHelp(TableHelp.get("Strings")))));
                part.blob().ifPresent(b -> {
                    TableContent strings = index.blobTable(b);
                    parts.add(StructureNode.leaf("Strings (%,d)".formatted(strings.rows().size()),
                            strings.withHelp(TableHelp.get("Inflection Strings"))));
                });
                part.problem().ifPresent(p -> parts.add(StructureNode.leaf("Error", new EmptyContent(p))));
                children.add(raw.withChildren(parts));
            }
            int last = index.firstRecord() + index.recordCount() - 1;
            String records = last == index.firstRecord()
                    ? "record " + last : "records %d\u2013%d".formatted(index.firstRecord(), last);
            return StructureNode.group("%s (%s)".formatted(index.name(), records), children);
        }

        private static StructureNode dictionaryNode(PalmDatabase db, HuffCdicDictionary dictionary, String[] labels) {
            List<StructureNode> children = new ArrayList<>();
            dictionary.error().ifPresent(e -> children.add(StructureNode.leaf("Error", new EmptyContent(e))));
            for (int i = dictionary.firstRecord(); i < dictionary.firstRecord() + dictionary.count(); i++) {
                StructureNode raw = recordNode(db, i, labels[i]);
                List<StructureNode> parts = new ArrayList<>();
                int cdicIndex = i - dictionary.firstRecord() - 1;
                if (cdicIndex < 0 && dictionary.huff().isPresent()) {
                    HuffRecord huff = dictionary.huff().get();
                    parts.add(StructureNode.leaf("HUFF Header", new HeaderContent(huff.fields())));
                    parts.add(StructureNode.leaf("Cache Table", huff.cacheTable().withHelp(TableHelp.get("Cache Table"))));
                    parts.add(StructureNode.leaf("Base Table", huff.baseTable().withHelp(TableHelp.get("Base Table"))));
                } else if (cdicIndex >= 0 && cdicIndex < dictionary.cdics().size()) {
                    CdicRecord cdic = dictionary.cdics().get(cdicIndex);
                    parts.add(StructureNode.leaf("CDIC Header", new HeaderContent(cdic.fields())));
                    parts.add(StructureNode.leaf("Phrases (%,d)".formatted(cdic.phrases().size()),
                            cdic.phraseTable().withHelp(TableHelp.get("Phrases"))));
                }
                children.add(raw.withChildren(parts));
            }
            return StructureNode.group("HUFF/CDIC Dictionary (%d)".formatted(dictionary.count()), children);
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
            return new StructureNode("Record " + start, raw.content(), headers).withRecord(start);
        }
    }

    private static StructureNode recordNode(PalmDatabase db, int index, String label) {
        RecordEntry e = db.records().get(index);
        String title = "Record " + index + (label.isEmpty() || label.equals(RecordKind.UNKNOWN.label()) ? "" : " — " + label);
        NodeContent content = e.problem().isPresent()
                ? new EmptyContent("Record %d has an invalid offset (%s).".formatted(index, e.problem().get()))
                : new BinaryContent(e.offset(), db.recordData(index));
        return StructureNode.leaf(title, content).withRecord(index);
    }

    /** A record with the children that show its layout and decoded content. */
    private static StructureNode detailedRecordNode(PalmDatabase db, int index, String label, RecordKind kind,
                                                    RecordDetails.Context context) {
        StructureNode raw = recordNode(db, index, label);
        return raw.withChildren(RecordDetails.children(db, index, kind, context));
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
        return new TableContent(List.of("#", "Offset", "Size", "Attributes", "Unique ID", "Content"), rows)
                .withHelp(TableHelp.get("Record List"))
                .withRowRecords(db.records().stream().map(e -> OptionalInt.of(e.index())).toList());
    }
}
