package pl.marcinchwedczuk.mobiviewer.domain.mobi;

import org.junit.jupiter.api.Test;
import pl.marcinchwedczuk.mobiviewer.domain.palmdb.PalmDbBuilder;
import pl.marcinchwedczuk.mobiviewer.domain.structure.*;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class MobiStructureLoaderTest {
    private static final byte[] JPEG = { (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0 };

    private static List<String> titles(StructureNode node) {
        return node.children().stream().map(StructureNode::title).toList();
    }

    private static StructureNode child(StructureNode node, String title) {
        return node.children().stream().filter(c -> c.title().equals(title)).findFirst().orElseThrow();
    }

    @Test
    void single_mobi6_section() throws Exception {
        StructureNode root = MobiStructureLoader.build("book.mobi", new PalmDbBuilder()
                .record(new HeaderRecordBuilder().textRecordCount(2).textLength(6).build())
                .record("text ").record("1") // ASCII letters are PalmDOC literals
                .record(JPEG).record(JPEG)
                .record("FLIS\0\0\0\u0008")
                .build());

        assertThat(titles(root)).containsExactly("PalmDB Header", "Record List (6)", "MOBI 6");

        StructureNode section = child(root, "MOBI 6");
        assertThat(titles(section)).containsExactly("Record 0", "Text Records (2)", "Images (2)", "Record 5 — FLIS");

        StructureNode headerRecord = child(section, "Record 0");
        assertThat(headerRecord.content()).isInstanceOf(BinaryContent.class);
        assertThat(titles(headerRecord)).containsExactly("PalmDOC Header", "MOBI Header");
        StructureNode text = child(section, "Text Records (2)");
        assertThat(titles(text)).containsExactly("Book Text", "Record 1 — Text", "Record 2 — Text");
        assertThat(((TextContent) child(text, "Book Text").content()).text()).isEqualTo("text 1");
        assertThat(titles(child(text, "Record 1 — Text"))).containsExactly("Record Layout", "Decompressed Text");
        assertThat(titles(child(section, "Images (2)"))).containsExactly("Record 3 — JPEG", "Record 4 — JPEG");

        TableContent list = (TableContent) child(root, "Record List (6)").content();
        assertThat(list.rows()).extracting(row -> row.getLast())
                .containsExactly("MOBI headers", "Text", "Text", "JPEG", "JPEG", "FLIS");
    }

    @Test
    void record0_shows_exth_and_full_name_and_cover_is_marked() throws Exception {
        StructureNode root = MobiStructureLoader.build("book.mobi", new PalmDbBuilder()
                .record(new HeaderRecordBuilder().textRecordCount(1).textLength(4).firstImageRecord(2)
                        .exth(100, "Author").exthInt(201, 1).exthInt(202, 0)
                        .fullName("Title", 16).build())
                .record("text")
                .record(JPEG).record(JPEG)
                .build());

        StructureNode section = child(root, "MOBI 6");
        assertThat(titles(child(section, "Record 0")))
                .containsExactly("PalmDOC Header", "MOBI Header", "EXTH Header", "Full Name");
        assertThat(titles(child(section, "Images (2)")))
                .containsExactly("Record 2 \u2014 JPEG (thumbnail)", "Record 3 \u2014 JPEG (cover)");
    }

    @Test
    void joint_mobi6_and_kf8_sections() throws Exception {
        StructureNode root = MobiStructureLoader.build("book.mobi", new PalmDbBuilder()
                .record(new HeaderRecordBuilder().fileVersion(6).textRecordCount(1).textLength(4).build())
                .record("text")
                .record("BOUNDARY")
                .record(new HeaderRecordBuilder().fileVersion(8).textRecordCount(2).textLength(20).build())
                .record("kf8 text 1").record("kf8 text 2")
                .record(new byte[] { (byte) 0xE9, (byte) 0x8E, 0x0D, 0x0A })
                .build());

        assertThat(titles(root)).containsExactly(
                "PalmDB Header", "Record List (7)", "MOBI 6", "Record 2 — BOUNDARY", "KF8");
        assertThat(titles(child(root, "KF8")))
                .containsExactly("Record 3", "Text Records (2)", "Record 6 — EOF");
        assertThat(titles(child(child(root, "KF8"), "Text Records (2)")))
                .containsExactly("Book Text", "Record 4 — Text", "Record 5 — Text");
    }

    @Test
    void text_length_mismatch_is_reported() throws Exception {
        StructureNode root = MobiStructureLoader.build("book.mobi", new PalmDbBuilder()
                .record(new HeaderRecordBuilder().textRecordCount(1).textLength(100).build())
                .record("text").build());

        StructureNode text = child(child(root, "MOBI 6"), "Text Records (1)");
        assertThat(titles(text)).containsExactly("Book Text", "Error", "Record 1 — Text");
        assertThat(((EmptyContent) child(text, "Error").content()).message())
                .isEqualTo("Decompressed text has 4 bytes, the PalmDOC header says 100.");
    }

    @Test
    void huff_cdic_text_is_decompressed_and_dictionary_shown() throws Exception {
        StructureNode root = MobiStructureLoader.build("book.azw3", new PalmDbBuilder()
                .record(new HeaderRecordBuilder().textRecordCount(1).textLength(8)
                        .compression(PalmDocHeader.COMPRESSION_HUFF_CDIC).huffman(2, 2).build())
                .record(HuffCdicTestData.COMPRESSED)
                .record(HuffCdicTestData.huff())
                .record(HuffCdicTestData.cdic())
                .build());

        StructureNode section = child(root, "MOBI 6");
        assertThat(titles(section)).containsExactly("Record 0", "Text Records (1)", "HUFF/CDIC Dictionary (2)");
        StructureNode text = child(section, "Text Records (1)");
        assertThat(titles(text)).containsExactly("Book Text", "Record 1 — Text");
        assertThat(((TextContent) child(text, "Book Text").content()).text()).isEqualTo(HuffCdicTestData.DECOMPRESSED);

        StructureNode dictionary = child(section, "HUFF/CDIC Dictionary (2)");
        assertThat(titles(dictionary)).containsExactly("Record 2 — HUFF", "Record 3 — CDIC");
        assertThat(titles(child(dictionary, "Record 2 — HUFF"))).containsExactly("HUFF Header", "Cache Table", "Base Table");
        assertThat(titles(child(dictionary, "Record 3 — CDIC"))).containsExactly("CDIC Header", "Phrases (4)");
    }

    @Test
    void broken_huff_cdic_dictionary_is_reported() throws Exception {
        byte[] cdic = HuffCdicTestData.cdic();
        cdic[0] = 'X';
        StructureNode root = MobiStructureLoader.build("book.azw3", new PalmDbBuilder()
                .record(new HeaderRecordBuilder().textRecordCount(1)
                        .compression(PalmDocHeader.COMPRESSION_HUFF_CDIC).huffman(2, 2).build())
                .record(HuffCdicTestData.COMPRESSED).record(HuffCdicTestData.huff()).record(cdic)
                .build());

        StructureNode section = child(root, "MOBI 6");
        assertThat(titles(child(section, "HUFF/CDIC Dictionary (2)"))).containsExactly("Error", "Record 2 — HUFF", "Record 3"); // broken magic: kind not detected
        StructureNode text = child(section, "Text Records (1)");
        assertThat(((EmptyContent) child(text, "Book Text").content()).message())
                .startsWith("The HUFF/CDIC dictionary cannot be read: Not a CDIC record");
    }

    @Test
    void kf8_text_length_is_checked_against_fdst() throws Exception {
        // PalmDOC Text Length covers only the HTML flow (4 bytes); the FDST record says the text ends at 6.
        byte[] fdst = java.nio.ByteBuffer.allocate(28).put("FDST".getBytes()).putInt(12).putInt(2)
                .putInt(0).putInt(4).putInt(4).putInt(6).array();
        StructureNode root = MobiStructureLoader.build("book.azw3", new PalmDbBuilder()
                .record(new HeaderRecordBuilder().fileVersion(8).textRecordCount(1).textLength(4).fdstRecord(2).build())
                .record("htmlcs").record(fdst)
                .build());

        assertThat(titles(child(child(root, "KF8"), "Text Records (1)"))).containsExactly("Book Text", "Record 1 — Text");
    }

    @Test
    void unknown_compression_is_explained_not_reported_as_error() throws Exception {
        StructureNode root = MobiStructureLoader.build("book.mobi", new PalmDbBuilder()
                .record(new HeaderRecordBuilder().textRecordCount(1).compression(3).build())
                .record("data").build());

        StructureNode text = child(child(root, "MOBI 6"), "Text Records (1)");
        assertThat(titles(text)).containsExactly("Book Text", "Record 1 — Text");
        assertThat(((EmptyContent) child(text, "Book Text").content()).message()).isEqualTo("Unknown compression 3.");
        assertThat(titles(child(text, "Record 1 — Text"))).containsExactly("Record Layout", "Decompressed Text");
    }

    @Test
    void header_parse_errors_are_shown_in_the_tree() throws Exception {
        byte[] headerRecord = new HeaderRecordBuilder().build();
        java.nio.ByteBuffer.wrap(headerRecord).putInt(20, 4); // MOBI header shorter than its own length field

        StructureNode root = MobiStructureLoader.build("book.mobi", new PalmDbBuilder()
                .record(java.util.Arrays.copyOf(headerRecord, 22)).record("text").build());

        StructureNode record0 = child(child(root, "Book"), "Record 0");
        assertThat(titles(record0)).containsExactly("PalmDOC Header", "Error");
        assertThat(((EmptyContent) child(record0, "Error").content()).message())
                .contains("Cannot parse headers").contains("MOBI header");
    }

    @Test
    void palmdoc_file_without_mobi_header() throws Exception {
        StructureNode root = MobiStructureLoader.build("doc.pdb", new PalmDbBuilder().typeAndCreator("TEXtREAd")
                .record(new HeaderRecordBuilder().withoutMobiHeader().textRecordCount(1).build())
                .record("text").build());

        assertThat(titles(child(root, "PalmDOC"))).containsExactly("Record 0", "Text Records (1)");
        assertThat(titles(child(child(root, "PalmDOC"), "Record 0"))).containsExactly("PalmDOC Header");
    }
}
