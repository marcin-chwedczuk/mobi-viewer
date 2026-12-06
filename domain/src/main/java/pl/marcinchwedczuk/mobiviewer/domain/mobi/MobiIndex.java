package pl.marcinchwedczuk.mobiviewer.domain.mobi;

import pl.marcinchwedczuk.mobiviewer.domain.io.InvalidFileException;
import pl.marcinchwedczuk.mobiviewer.domain.palmdb.PalmDatabase;
import pl.marcinchwedczuk.mobiviewer.domain.palmdb.RecordEntry;
import pl.marcinchwedczuk.mobiviewer.domain.io.Formats;
import pl.marcinchwedczuk.mobiviewer.domain.structure.TableContent;

import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * An INDX index: the primary INDX record, the data INDX records with the entries, and the CNCX
 * records with the strings the entries refer to, in this order.
 *
 * @param name   the MOBI header field pointing to the index, e.g. "NCX Index"
 * @param parts  the records of the index, in file order
 * @param errors problems with the index as a whole (problems of single records are in their parts)
 */
public record MobiIndex(String name, IndexKind kind, int firstRecord, List<Part> parts, List<IndxRecord.Entry> entries,
                        Map<Long, String> strings, List<String> tagOrder, List<String> errors) {

    /** One record of the index; exactly one of {@code indx}, {@code cncx}, {@code problem} is present. */
    public record Part(int index, String label, Optional<IndxRecord> indx, Optional<CncxRecord> cncx,
                       Optional<String> problem) { }

    public MobiIndex {
        parts = List.copyOf(parts);
        entries = List.copyOf(entries);
        strings = Map.copyOf(strings);
        tagOrder = List.copyOf(tagOrder);
        errors = List.copyOf(errors);
    }

    public int recordCount() { return parts.size(); }

    /** The ORDT tables of the primary record, used by dictionaries to encode entry names. */
    public Optional<IndxRecord.Ordt> ordt() {
        return parts.getFirst().indx().flatMap(IndxRecord::ordt);
    }

    /** The index name stored in the primary record (dictionaries), or empty. */
    public String storedName() {
        return parts.getFirst().indx().map(r -> r.header().name()).orElse("");
    }

    public boolean contains(int index) {
        return index >= firstRecord && index < firstRecord + parts.size();
    }

    /**
     * @param first    absolute index of the primary record
     * @param end      index of the first record after the book part
     * @param fallback charset of the book, used when the index does not declare its own
     */
    static MobiIndex read(PalmDatabase db, String name, int first, int end, Charset fallback) {
        IndexKind kind = IndexKind.forHeaderField(name);
        List<Part> parts = new ArrayList<>();
        List<String> errors = new ArrayList<>();

        IndxRecord primary;
        try {
            primary = IndxRecord.parsePrimary(db.file(), start(db, first), end(db, first), kind, fallback);
        } catch (InvalidFileException e) {
            parts.add(new Part(first, "INDX", Optional.empty(), Optional.empty(), Optional.of(e.getMessage())));
            return new MobiIndex(name, kind, first, parts, List.of(), Map.of(), List.of(), errors);
        }
        parts.add(new Part(first, "INDX", Optional.of(primary), Optional.empty(), Optional.empty()));

        IndxRecord.Header h = primary.header();
        Charset charset = h.encoding() == MobiHeader.NO_RECORD ? fallback : TextEncoding.charset(h.encoding());
        if (h.encoding() != MobiHeader.NO_RECORD && !charset.equals(fallback)) {
            primary = reparse(db, first, kind, charset, primary);
            parts.set(0, new Part(first, "INDX", Optional.of(primary), Optional.empty(), Optional.empty()));
        }

        long dataCount = h.count(), cncxCount = h.cncxCount();
        if (first + 1 + dataCount + cncxCount > end) {
            errors.add("The index declares %d data and %d CNCX records, but the book part ends at record %d."
                    .formatted(dataCount, cncxCount, end - 1));
            dataCount = Math.min(dataCount, end - first - 1L);
            cncxCount = Math.min(cncxCount, end - first - 1L - dataCount);
        }

        List<IndxRecord.Entry> entries = new ArrayList<>();
        for (int i = 0; i < dataCount; i++) {
            int index = first + 1 + i;
            try {
                IndxRecord data = IndxRecord.parseData(db.file(), start(db, index), end(db, index), primary, charset);
                parts.add(new Part(index, "INDX", Optional.of(data), Optional.empty(), Optional.empty()));
                entries.addAll(data.entries());
                checkDescriptor(primary.descriptors().get(i), data, index, errors);
            } catch (InvalidFileException e) {
                parts.add(new Part(index, "INDX", Optional.empty(), Optional.empty(), Optional.of(e.getMessage())));
            }
        }

        Map<Long, String> strings = new HashMap<>();
        for (int i = 0; i < cncxCount; i++) {
            int index = (int) (first + 1 + dataCount + i);
            try {
                CncxRecord cncx = CncxRecord.parse(db.file(), start(db, index), end(db, index), i, charset);
                parts.add(new Part(index, "CNCX", Optional.empty(), Optional.of(cncx), Optional.empty()));
                cncx.strings().forEach(s -> strings.put(s.key(), s.text()));
            } catch (InvalidFileException e) {
                parts.add(new Part(index, "CNCX", Optional.empty(), Optional.empty(), Optional.of(e.getMessage())));
            }
        }

        boolean allData = parts.stream().limit(1 + dataCount).allMatch(p -> p.problem().isEmpty());
        if (allData && entries.size() != h.totalCount()) {
            errors.add("The index has %,d entries, the primary INDX record says %,d."
                    .formatted(entries.size(), h.totalCount()));
        }

        List<String> tagOrder = new ArrayList<>();
        Set<Integer> seen = new LinkedHashSet<>();
        for (IndxRecord.Tag tag : primary.tags()) {
            if (!tag.endFlag() && seen.add(tag.tag())) tagOrder.add(Integer.toString(tag.tag()));
        }
        return new MobiIndex(name, kind, first, parts, entries, strings, tagOrder, errors);
    }

    private static IndxRecord reparse(PalmDatabase db, int first, IndexKind kind, Charset charset, IndxRecord fallback) {
        try {
            return IndxRecord.parsePrimary(db.file(), start(db, first), end(db, first), kind, charset);
        } catch (InvalidFileException e) {
            return fallback;
        }
    }

    private static void checkDescriptor(IndxRecord.Descriptor d, IndxRecord data, int index, List<String> errors) {
        int count = data.entries().size();
        String last = count > 0 ? data.entries().getLast().ident() : "";
        if (d.entryCount() != count || !d.lastEntry().equals(last)) {
            errors.add("Record %d has %,d entries ending with %s, the primary INDX record says %,d ending with %s."
                    .formatted(index, count, Formats.quoted(last), d.entryCount(), Formats.quoted(d.lastEntry())));
        }
    }

    private static int start(PalmDatabase db, int index) throws InvalidFileException {
        RecordEntry e = db.records().get(index);
        if (e.problem().isPresent()) throw new InvalidFileException("Invalid record offset.");
        return (int) e.offset();
    }

    private static int end(PalmDatabase db, int index) {
        RecordEntry e = db.records().get(index);
        return (int) (e.offset() + e.size());
    }

    /** All entries, one column per tag; CNCX string offsets are shown with their strings. */
    public TableContent entriesTable() {
        List<String> columns = new ArrayList<>(List.of("#", kind.identColumn()));
        tagOrder.forEach(tag -> columns.add(kind.tagColumn(Integer.parseInt(tag))));
        List<List<String>> rows = new ArrayList<>(entries.size());
        for (int i = 0; i < entries.size(); i++) {
            IndxRecord.Entry e = entries.get(i);
            List<String> row = new ArrayList<>(List.of(Integer.toString(i), e.ident()));
            for (String t : tagOrder) {
                int tag = Integer.parseInt(t);
                List<Long> values = e.values().getOrDefault(tag, List.of());
                row.add(values.stream().map(v -> kind.isCncxTag(tag) ? cncxValue(v)
                                : kind.isEntryTag(tag) ? entryValue(v) : Long.toString(v))
                        .collect(Collectors.joining(", ")));
            }
            rows.add(row);
        }
        return new TableContent(columns, rows);
    }

    /** E.g. {@code 86126 (tausendfach)}. */
    private String entryValue(long number) {
        return number < entries.size()
                ? "%d (%s)".formatted(number, entries.get((int) number).ident())
                : number + " (no such entry)";
    }

    private String cncxValue(long key) {
        String text = strings.get(key);
        return text != null ? Formats.quoted(text) : key + " (no such string)";
    }
}
