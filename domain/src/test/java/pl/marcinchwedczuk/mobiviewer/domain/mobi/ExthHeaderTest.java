package pl.marcinchwedczuk.mobiviewer.domain.mobi;

import org.junit.jupiter.api.Test;
import pl.marcinchwedczuk.mobiviewer.domain.help.HelpCatalog;
import pl.marcinchwedczuk.mobiviewer.domain.io.InvalidFileException;
import pl.marcinchwedczuk.mobiviewer.domain.structure.Field;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ExthHeaderTest {
    private static final ExthHeader.Context CONTEXT =
            new ExthHeader.Context(StandardCharsets.UTF_8, 163, 0, 200);

    private static ExthHeader parse(byte[] record, ExthHeader.Context context) throws InvalidFileException {
        MobiHeader mobi = MobiHeader.parse(ByteBuffer.wrap(record), 0, record.length, 0);
        return ExthHeader.parse(ByteBuffer.wrap(record), mobi.end(), record.length, context);
    }

    private static Field field(ExthHeader exth, String name) {
        return exth.fields().stream().filter(f -> f.name().equals(name)).findFirst().orElseThrow();
    }

    @Test
    void parses_and_formats_entries() throws Exception {
        byte[] record = new HeaderRecordBuilder()
                .exth(100, "Karel Čapek")
                .exth(100, "Second Author")
                .exth(501, "EBOK")
                .exthInt(201, 4)
                .exthInt(204, 201)
                .exth(131, new byte[4])
                .exth(9999, new byte[] { 1, 2, 3 })
                .build();

        ExthHeader exth = parse(record, CONTEXT);

        assertThat(exth.entries()).extracting(ExthHeader.Entry::type).containsExactly(100, 100, 501, 201, 204, 131, 9999);
        assertThat(exth.fields()).extracting(Field::name).containsExactly(
                "Identifier", "Header Length", "Record Count",
                "Author (100)", "Author (100)", "Document Type (501)", "Cover Offset (201)",
                "Creator Software (204)", "Unknown (131)", "Unknown (9999)");
        assertThat(exth.fields().get(3).value()).isEqualTo("\"Karel Čapek\"");
        assertThat(exth.fields().get(3).size()).isEqualTo(8 + "Karel Čapek".getBytes(StandardCharsets.UTF_8).length);
        assertThat(field(exth, "Document Type (501)").value()).isEqualTo("\"EBOK\" (book)");
        assertThat(field(exth, "Cover Offset (201)").value()).isEqualTo("4 → record 167");
        assertThat(field(exth, "Creator Software (204)").value()).isEqualTo("201 (KindleGen for Linux)");
        assertThat(field(exth, "Unknown (131)").value()).isEqualTo("0 (00 00 00 00)");
        assertThat(field(exth, "Unknown (9999)").value()).isEqualTo("01 02 03");
        assertThat(field(exth, "Unknown (9999)").helpHtml()).contains("unknown meaning");
        assertThat(exth.coverRecord(CONTEXT)).hasValue(167);
        assertThat(exth.thumbnailRecord(CONTEXT)).isEmpty();
    }

    @Test
    void cover_offsets_are_relative_to_kf8_header_record_and_checked_against_record_count() throws Exception {
        byte[] record = new HeaderRecordBuilder().exthInt(201, 4).build();

        var kf8 = new ExthHeader.Context(StandardCharsets.UTF_8, 10, 178, 200);
        assertThat(parse(record, kf8).coverRecord(kf8)).hasValue(192);

        var outside = new ExthHeader.Context(StandardCharsets.UTF_8, 216, 178, 398);
        ExthHeader exth = parse(record, outside);
        assertThat(exth.coverRecord(outside)).isEmpty();
        assertThat(field(exth, "Cover Offset (201)").value()).isEqualTo("4 (points outside of the file)");
    }

    @Test
    void rejects_entry_longer_than_header() {
        byte[] record = new HeaderRecordBuilder().exth(100, "Author").build();
        int firstEntryLength = 16 + 0x108 + 12 + 4;
        ByteBuffer.wrap(record).putInt(firstEntryLength, 1000);

        assertThatThrownBy(() -> parse(record, CONTEXT))
                .isInstanceOf(InvalidFileException.class)
                .hasMessageContaining("invalid length 1000");
    }

    @Test
    void rejects_missing_identifier() {
        byte[] record = new HeaderRecordBuilder().exth(100, "Author").build();
        record[16 + 0x108] = 'X';
        assertThatThrownBy(() -> parse(record, CONTEXT)).hasMessageContaining("no \"EXTH\"");
    }

    @Test
    void every_known_type_has_help_and_every_help_entry_is_used() {
        Set<String> helpKeys = HelpCatalog.load(ExthHeader.class, "Exth.help").fieldNames();
        Set<String> expected = new HashSet<>(Set.of("Identifier", "Header Length", "Record Count", "Padding", "unknown"));
        expected.addAll(ExthType.all().keySet().stream().map(String::valueOf).collect(Collectors.toSet()));

        assertThat(helpKeys).containsExactlyInAnyOrderElementsOf(expected);
    }
}
