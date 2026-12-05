package pl.marcinchwedczuk.mobiviewer.domain.mobi;

import org.junit.jupiter.api.Test;
import pl.marcinchwedczuk.mobiviewer.domain.help.HelpCatalog;
import pl.marcinchwedczuk.mobiviewer.domain.io.InvalidFileException;
import pl.marcinchwedczuk.mobiviewer.domain.structure.Field;

import java.nio.ByteBuffer;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MobiHeaderTest {
    private static MobiHeader parse(byte[] record, int headerRecordIndex) throws InvalidFileException {
        return MobiHeader.parse(ByteBuffer.wrap(record), 0, record.length, headerRecordIndex);
    }

    private static Field field(MobiHeader header, String name) {
        return header.fields().stream().filter(f -> f.name().equals(name)).findFirst().orElseThrow();
    }

    private static List<String> names(MobiHeader header) {
        return header.fields().stream().map(Field::name).toList();
    }

    @Test
    void mobi6_header() throws Exception {
        MobiHeader header = parse(new HeaderRecordBuilder().fileVersion(6).build(), 0);

        assertThat(header.fileVersion()).isEqualTo(6);
        assertThat(header.isKf8()).isFalse();
        assertThat(header.textEncoding()).isEqualTo(MobiHeader.ENCODING_UTF8);
        assertThat(names(header)).contains("First Content Record", "Last Content Record", "Unknown 0xF8")
                .doesNotContain("FDST Record", "Fragment Index");
        assertThat(field(header, "First Content Record").offset()).isEqualTo(0xC0);
        assertThat(field(header, "FCIS Record").value()).isEqualTo("3");
        assertThat(names(header).getLast()).isEqualTo("Unknown (rest of header)");
        assertThat(field(header, "Unknown (rest of header)").size()).isEqualTo(16 + 0x108 - 0x108);
    }

    @Test
    void kf8_header_with_relative_record_numbers() throws Exception {
        MobiHeader header = parse(new HeaderRecordBuilder().fileVersion(8).build(), 178);

        assertThat(header.isKf8()).isTrue();
        assertThat(names(header)).contains("FDST Record", "FDST Count", "Fragment Index", "Skeleton Index",
                "DATP Record", "Guide Index").doesNotContain("First Content Record", "Unknown 0xF8");
        assertThat(field(header, "FDST Record").value()).isEqualTo("none (0xFFFFFFFF)");
        assertThat(field(header, "FCIS Record").value()).isEqualTo("3 → record 181");
    }

    @Test
    void reads_only_fields_that_fit_in_header_length() throws Exception {
        MobiHeader header = parse(new HeaderRecordBuilder().mobiHeaderLength(0xE4).build(), 0);

        assertThat(names(header).getLast()).isEqualTo("Extra Record Data Flags");
        Field last = header.fields().getLast();
        assertThat(last.offset() + last.size()).isEqualTo(16 + 0xE4);
    }

    @Test
    void header_length_beyond_record_end_is_capped() throws Exception {
        byte[] record = new HeaderRecordBuilder().build();
        ByteBuffer.wrap(record).putInt(20, 100_000);

        MobiHeader header = parse(record, 0);

        Field last = header.fields().getLast();
        assertThat(last.offset() + last.size()).isEqualTo(record.length);
    }

    @Test
    void rejects_record_without_mobi_identifier() {
        byte[] record = new HeaderRecordBuilder().withoutMobiHeader().build();
        assertThatThrownBy(() -> parse(record, 0))
                .isInstanceOf(InvalidFileException.class)
                .hasMessageContaining("MOBI header");
    }

    @Test
    void help_texts_match_field_names_exactly() throws Exception {
        Set<String> parsed = new HashSet<>();
        parsed.addAll(names(parse(new HeaderRecordBuilder().fileVersion(6).build(), 0)));
        parsed.addAll(names(parse(new HeaderRecordBuilder().fileVersion(8).build(), 0)));

        assertThat(HelpCatalog.load(MobiHeader.class, "MobiHeader.help").fieldNames())
                .containsExactlyInAnyOrderElementsOf(parsed);
    }
}
