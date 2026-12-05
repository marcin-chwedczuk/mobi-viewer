package pl.marcinchwedczuk.mobiviewer.domain.mobi;

import org.junit.jupiter.api.Test;
import pl.marcinchwedczuk.mobiviewer.domain.palmdb.PalmDbBuilder;
import pl.marcinchwedczuk.mobiviewer.domain.structure.*;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class MobiStructureLoaderTest {
    @Test
    void builds_tree_with_header_record_list_and_records() throws Exception {
        StructureNode root = MobiStructureLoader.build("book.mobi", new PalmDbBuilder()
                .record("record zero").record("text").record("FLIS\0\0\0\u0008").build());

        assertThat(root.title()).isEqualTo("book.mobi");
        assertThat(root.children()).extracting(StructureNode::title)
                .containsExactly("PalmDB Header", "Record List (3)", "Records");
        assertThat(root.children().get(0).content()).isInstanceOf(HeaderContent.class);

        TableContent list = (TableContent) root.children().get(1).content();
        assertThat(list.rows()).hasSize(3);
        assertThat(list.rows().get(2)).containsExactly("2", "0x00000077", "8", "0x00", "4", "FLIS");

        List<StructureNode> records = root.children().get(2).children();
        assertThat(records).extracting(StructureNode::title)
                .containsExactly("Record 0 — MOBI headers", "Record 1", "Record 2 — FLIS");
        BinaryContent text = (BinaryContent) records.get(1).content();
        assertThat(text.baseOffset()).isEqualTo(78 + 3 * 8 + 2 + "record zero".length());
        assertThat(text.data().remaining()).isEqualTo(4);
    }
}
