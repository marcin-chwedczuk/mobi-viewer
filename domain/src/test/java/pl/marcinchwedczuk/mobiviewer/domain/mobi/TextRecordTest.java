package pl.marcinchwedczuk.mobiviewer.domain.mobi;

import org.junit.jupiter.api.Test;
import pl.marcinchwedczuk.mobiviewer.domain.help.HelpCatalog;
import pl.marcinchwedczuk.mobiviewer.domain.io.InvalidFileException;
import pl.marcinchwedczuk.mobiviewer.domain.structure.Field;

import java.nio.ByteBuffer;
import java.util.HexFormat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TextRecordTest {
    private static TextRecord parse(String hex, long flags) throws InvalidFileException {
        byte[] bytes = HexFormat.of().parseHex(hex);
        return TextRecord.parse(ByteBuffer.wrap(bytes), 0, bytes.length, flags, b -> b.length + " bytes");
    }

    private static String hex(ByteBuffer buffer) {
        byte[] bytes = new byte[buffer.remaining()];
        buffer.get(buffer.position(), bytes);
        return HexFormat.of().formatHex(bytes);
    }

    @Test
    void no_trailing_entries() throws Exception {
        TextRecord record = parse("41424344", 0);
        assertThat(hex(record.text())).isEqualTo("41424344");
        assertThat(record.fields()).extracting(Field::name).containsExactly("Text Data");
    }

    @Test
    void multibyte_overlap_and_tbs_entry() throws Exception {
        // text "4142" + overlap bytes "809d" + count byte 02 + TBS entry "aabb" with size 3 (0x83)
        TextRecord record = parse("4142" + "809d02" + "aabb83", 0b11);

        assertThat(hex(record.text())).isEqualTo("4142");
        assertThat(hex(record.multibyteOverlap())).isEqualTo("809d");
        assertThat(record.fields()).extracting(Field::name)
                .containsExactly("Text Data", "Multibyte Overlap", "TBS Indexing Data");
        assertThat(record.fields()).extracting(Field::offset).containsExactly(0L, 2L, 5L);
        assertThat(record.fields()).extracting(Field::size).containsExactly(2, 3, 3);
    }

    @Test
    void entries_for_higher_bits_come_first_in_the_file() throws Exception {
        // bit 3 entry (size 2) before bit 1 entry (size 1)
        TextRecord record = parse("41" + "ee82" + "81", 0b1010);
        assertThat(record.fields()).extracting(Field::name)
                .containsExactly("Text Data", "Trailing Entry (bit 3)", "TBS Indexing Data");
        assertThat(record.fields().get(1).helpHtml()).contains("unknown meaning");
    }

    @Test
    void multi_byte_entry_size() throws Exception {
        // size 130 = 0b1_0000010 stored as 81 02: first byte has the high bit set
        String entry = "00".repeat(128) + "8102";
        TextRecord record = parse("4142" + entry, 0b10);
        assertThat(record.fields().get(1).size()).isEqualTo(130);
        assertThat(hex(record.text())).isEqualTo("4142");
    }

    @Test
    void rejects_entry_larger_than_record() {
        assertThatThrownBy(() -> parse("41" + "85", 0b10))
                .isInstanceOf(InvalidFileException.class)
                .hasMessageContaining("Invalid size 5");
    }

    @Test
    void help_entries_exist() {
        assertThat(HelpCatalog.load(TextRecord.class, "TextRecord.help").fieldNames()).containsExactlyInAnyOrder(
                "Text Data", "Multibyte Overlap", "TBS Indexing Data", "Uncrossable Breaks", "Trailing Entry");
    }
}
