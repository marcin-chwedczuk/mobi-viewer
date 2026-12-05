package pl.marcinchwedczuk.mobiviewer.domain.mobi;

import pl.marcinchwedczuk.mobiviewer.domain.io.InvalidFileException;
import pl.marcinchwedczuk.mobiviewer.domain.palmdb.PalmDatabase;
import pl.marcinchwedczuk.mobiviewer.domain.palmdb.RecordEntry;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The HUFF record and CDIC records of a section, as referenced by the MOBI header's
 * <i>Huffman Record Offset</i> and <i>Huffman Record Count</i>.
 *
 * @param firstRecord absolute index of the HUFF record
 * @param count       number of records (HUFF + CDICs)
 * @param error       why the dictionary could not be read; then {@code decoder} is empty
 */
public record HuffCdicDictionary(int firstRecord, int count, Optional<HuffRecord> huff, List<CdicRecord> cdics,
                                 Optional<HuffCdicDecoder> decoder, Optional<String> error) {
    public HuffCdicDictionary {
        cdics = List.copyOf(cdics);
    }

    /**
     * @param headerRecordIndex record numbers in the MOBI header are relative to it (KF8 part of joint files)
     * @param sectionEnd        index of the first record after the section
     */
    static Optional<HuffCdicDictionary> read(PalmDatabase db, MobiHeader mobi, int headerRecordIndex, int sectionEnd) {
        if (mobi.huffmanRecordCount() == 0) return Optional.empty();
        long first = headerRecordIndex + mobi.huffmanRecordOffset();
        long count = mobi.huffmanRecordCount();
        if (first <= headerRecordIndex || first + count > sectionEnd) {
            return Optional.of(new HuffCdicDictionary((int) Math.min(first, Integer.MAX_VALUE), 0, Optional.empty(),
                    List.of(), Optional.empty(), Optional.of("HUFF/CDIC records %d-%d are outside of the book part."
                    .formatted(first, first + count - 1))));
        }

        Optional<HuffRecord> huff = Optional.empty();
        List<CdicRecord> cdics = new ArrayList<>();
        try {
            huff = Optional.of(HuffRecord.parse(db.file(), start(db, (int) first), end(db, (int) first)));
            int phrases = 0;
            for (int i = (int) first + 1; i < first + count; i++) {
                CdicRecord cdic = CdicRecord.parse(db.file(), start(db, i), end(db, i), phrases);
                cdics.add(cdic);
                phrases += cdic.phrases().size();
            }
            var decoder = new HuffCdicDecoder(huff.get(), cdics);
            return Optional.of(new HuffCdicDictionary((int) first, (int) count, huff, cdics, Optional.of(decoder),
                    Optional.empty()));
        } catch (InvalidFileException e) {
            return Optional.of(new HuffCdicDictionary((int) first, (int) count, huff, cdics, Optional.empty(),
                    Optional.of(e.getMessage())));
        }
    }

    private static int start(PalmDatabase db, int index) throws InvalidFileException {
        RecordEntry e = db.records().get(index);
        if (e.problem().isPresent()) throw new InvalidFileException("Record %d has an invalid offset.".formatted(index));
        return (int) e.offset();
    }

    private static int end(PalmDatabase db, int index) {
        RecordEntry e = db.records().get(index);
        return (int) (e.offset() + e.size());
    }

    public boolean contains(int index) {
        return index >= firstRecord && index < firstRecord + count;
    }
}
