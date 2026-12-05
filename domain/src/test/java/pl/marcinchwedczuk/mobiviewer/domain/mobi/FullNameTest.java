package pl.marcinchwedczuk.mobiviewer.domain.mobi;

import org.junit.jupiter.api.Test;
import pl.marcinchwedczuk.mobiviewer.domain.help.HelpCatalog;
import pl.marcinchwedczuk.mobiviewer.domain.structure.Field;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class FullNameTest {
    @Test
    void title_between_paddings_covers_rest_of_record() throws Exception {
        byte[] record = new HeaderRecordBuilder().exth(100, "abc").fullName("Inwazja jaszczurów", 100).build();
        ByteBuffer file = ByteBuffer.wrap(record);
        MobiHeader mobi = MobiHeader.parse(file, 0, record.length, 0);
        var context = new ExthHeader.Context(StandardCharsets.UTF_8, -1, 0, 1);
        ExthHeader exth = ExthHeader.parse(file, mobi.end(), record.length, context);

        FullName name = FullName.parse(file, exth.end(), 0, record.length, mobi);

        assertThat(name.title()).hasValue("Inwazja jaszczurów");
        assertThat(name.fields()).extracting(Field::name)
                .containsExactly("Padding Before Full Name", "Full Name", "Padding After Full Name");
        assertThat(name.fields().getFirst().size()).isEqualTo(1); // EXTH of 12 + 11 bytes padded to 24
        Field last = name.fields().getLast();
        assertThat(last.offset() + last.size()).isEqualTo(record.length);
        assertThat(last.value()).isEqualTo("100 bytes, all 0x00");
    }

    @Test
    void invalid_offset_shows_rest_of_record_as_unknown() throws Exception {
        byte[] record = new HeaderRecordBuilder().fullName("Title", 10).build();
        ByteBuffer.wrap(record).putInt(0x54, 5); // full name offset inside the PalmDOC header
        ByteBuffer file = ByteBuffer.wrap(record);
        MobiHeader mobi = MobiHeader.parse(file, 0, record.length, 0);

        FullName name = FullName.parse(file, mobi.end(), 0, record.length, mobi);

        assertThat(name.title()).isEmpty();
        assertThat(name.fields()).extracting(Field::name).containsExactly("Unknown (rest of record)");
    }

    @Test
    void help_entries_exist_for_all_fields() {
        assertThat(HelpCatalog.load(FullName.class, "FullName.help").fieldNames()).containsExactlyInAnyOrder(
                "Padding Before Full Name", "Full Name", "Padding After Full Name", "Unknown (rest of record)");
    }
}
