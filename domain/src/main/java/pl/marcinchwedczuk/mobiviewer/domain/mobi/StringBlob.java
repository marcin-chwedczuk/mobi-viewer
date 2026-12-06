package pl.marcinchwedczuk.mobiviewer.domain.mobi;

import pl.marcinchwedczuk.mobiviewer.domain.structure.TableContent;

import java.nio.ByteBuffer;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.TreeSet;

/**
 * Text without structure, addressed by length and offset: the string record of inflection indexes
 * that use the older scheme with tag 7 (where other indexes have a CNCX record).
 *
 * @param padding zero bytes at the end
 */
public record StringBlob(byte[] bytes, int padding, Charset charset) {

    static StringBlob parse(ByteBuffer file, int start, int end, Charset charset) {
        int stop = end;
        while (stop > start && file.get(stop - 1) == 0) stop--;
        byte[] bytes = new byte[stop - start];
        file.get(start, bytes);
        return new StringBlob(bytes, end - stop, charset);
    }

    /** The text at the given place, or empty when it is not inside the record. */
    Optional<String> get(long length, long offset) {
        if (offset < 0 || length < 0 || offset + length > bytes.length) return Optional.empty();
        return Optional.of(new String(bytes, (int) offset, (int) length, charset));
    }

    /** The strings referenced as (length, offset) pairs, in record order. */
    TableContent table(List<long[]> references) {
        var places = new TreeSet<long[]>((a, b) -> a[1] != b[1] ? Long.compare(a[1], b[1]) : Long.compare(a[0], b[0]));
        places.addAll(references);
        List<List<String>> rows = new ArrayList<>();
        for (long[] p : places) {
            rows.add(List.of(Long.toString(p[1]), Long.toString(p[0]),
                    get(p[0], p[1]).map(pl.marcinchwedczuk.mobiviewer.domain.io.Formats::quoted).orElse("(outside of the record)")));
        }
        return new TableContent(List.of("Offset", "Length", "Text"), rows);
    }
}
