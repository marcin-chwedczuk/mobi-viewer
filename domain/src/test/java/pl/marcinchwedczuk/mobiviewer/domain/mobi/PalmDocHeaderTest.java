package pl.marcinchwedczuk.mobiviewer.domain.mobi;

import org.junit.jupiter.api.Test;
import pl.marcinchwedczuk.mobiviewer.domain.help.HelpCatalog;
import pl.marcinchwedczuk.mobiviewer.domain.io.InvalidFileException;
import pl.marcinchwedczuk.mobiviewer.domain.structure.Field;

import java.nio.ByteBuffer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PalmDocHeaderTest {
    @Test
    void parses_fields() throws Exception {
        byte[] record = new HeaderRecordBuilder().textRecordCount(158).build();

        PalmDocHeader header = PalmDocHeader.parse(ByteBuffer.wrap(record), 0, record.length);

        assertThat(header.compression()).isEqualTo(PalmDocHeader.COMPRESSION_PALMDOC);
        assertThat(header.textRecordCount()).isEqualTo(158);
        assertThat(header.textRecordSize()).isEqualTo(4096);
        assertThat(header.fields().getFirst().value()).isEqualTo("2 (PalmDOC)");
        assertThat(header.fields()).extracting(Field::offset).containsExactly(0L, 2L, 4L, 8L, 10L, 12L, 14L);
    }

    @Test
    void rejects_too_short_record() {
        assertThatThrownBy(() -> PalmDocHeader.parse(ByteBuffer.allocate(10), 0, 10))
                .isInstanceOf(InvalidFileException.class)
                .hasMessageContaining("PalmDOC header");
    }

    @Test
    void help_texts_match_field_names_exactly() throws Exception {
        byte[] record = new HeaderRecordBuilder().build();
        var names = PalmDocHeader.parse(ByteBuffer.wrap(record), 0, record.length).fields().stream()
                .map(Field::name).toList();
        assertThat(HelpCatalog.load(PalmDocHeader.class, "PalmDocHeader.help").fieldNames())
                .containsExactlyInAnyOrderElementsOf(names);
    }
}
