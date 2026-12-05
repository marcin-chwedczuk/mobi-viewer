package pl.marcinchwedczuk.mobiviewer.domain.palmdb;

import org.junit.jupiter.api.Test;
import pl.marcinchwedczuk.mobiviewer.domain.io.InvalidFileException;
import pl.marcinchwedczuk.mobiviewer.domain.structure.Field;

import java.nio.ByteBuffer;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PalmDatabaseTest {
    @Test
    void parses_header_fields() throws Exception {
        PalmDatabase db = PalmDatabase.parse(new PalmDbBuilder()
                .name("Inwazja_jaszczurow").record("AAAA").record("BB").build());

        assertThat(db.name()).isEqualTo("Inwazja_jaszczurow");
        assertThat(db.typeAndCreator()).isEqualTo("BOOKMOBI");
        assertThat(db.headerFields()).extracting(Field::name).containsExactly(
                "Name", "Attributes", "Version", "Creation Date", "Modification Date", "Last Backup Date",
                "Modification Number", "App Info Offset", "Sort Info Offset", "Type", "Creator",
                "Unique ID Seed", "Next Record List ID", "Number of Records");

        assertThat(field(db, "Name").value()).isEqualTo("\"Inwazja_jaszczurow\"");
        assertThat(field(db, "Name").size()).isEqualTo(32);
        assertThat(field(db, "Creation Date").offset()).isEqualTo(0x24);
        assertThat(field(db, "Creation Date").value()).isEqualTo("2025-10-31 03:16:44 UTC (Unix epoch)");
        assertThat(field(db, "Type").value()).isEqualTo("\"BOOK\"");
        assertThat(field(db, "Number of Records").offset()).isEqualTo(0x4C);
        assertThat(field(db, "Number of Records").value()).isEqualTo("2");
    }

    @Test
    void every_header_field_has_help() throws Exception {
        PalmDatabase db = PalmDatabase.parse(new PalmDbBuilder().build());
        assertThat(db.headerFields()).allSatisfy(f -> assertThat(f.helpHtml()).as(f.name()).isNotBlank());
    }

    @Test
    void computes_record_sizes_and_exposes_data() throws Exception {
        PalmDatabase db = PalmDatabase.parse(new PalmDbBuilder().record("AAAA").record("BB").build());

        RecordEntry first = db.records().get(0);
        assertThat(first.entryOffset()).isEqualTo(78);
        assertThat(first.offset()).isEqualTo(78 + 2 * 8 + 2);
        assertThat(first.size()).isEqualTo(4);
        assertThat(first.uniqueId()).isEqualTo(0);
        assertThat(first.problem()).isEmpty();
        assertThat(db.records().get(1).size()).isEqualTo(2);
        assertThat(db.records().get(1).uniqueId()).isEqualTo(2);
        assertThat(db.recordData(1)).isEqualTo(ByteBuffer.wrap("BB".getBytes()));
    }

    @Test
    void rejects_files_shorter_than_header() {
        assertThatThrownBy(() -> PalmDatabase.parse(ByteBuffer.allocate(50)))
                .isInstanceOf(InvalidFileException.class)
                .hasMessageContaining("Not a PalmDB file");
    }

    @Test
    void rejects_truncated_record_list() {
        ByteBuffer file = new PalmDbBuilder().record("A").declaredRecordCount(1000).build();
        assertThatThrownBy(() -> PalmDatabase.parse(file))
                .isInstanceOf(InvalidFileException.class)
                .hasMessageContaining("1,000 records");
    }

    @Test
    void reports_invalid_record_offsets_without_failing() throws Exception {
        ByteBuffer file = new PalmDbBuilder().record("AAAA").record("BB").build();
        file.putInt(PalmDatabase.HEADER_SIZE + PalmDatabase.RECORD_ENTRY_SIZE, 0x7FFF_FFFF); // record 1 offset

        PalmDatabase db = PalmDatabase.parse(file);

        assertThat(db.records().get(0).problem()).isPresent(); // ends after its successor's (bogus) start
        assertThat(db.records().get(1).problem()).isEqualTo(Optional.of("offset outside of the data area"));
        assertThat(db.records().get(1).size()).isZero();
        assertThat(db.recordData(1).remaining()).isZero();
    }

    private static Field field(PalmDatabase db, String name) {
        return db.headerFields().stream().filter(f -> f.name().equals(name)).findFirst().orElseThrow();
    }
}
