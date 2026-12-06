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
        assertThat(child(text, "Book Text").fileName()).hasValue("book.html");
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

    private static IndexBuilder ncx() {
        var index = new IndexBuilder();
        int dedication = index.nextStringKey();
        index.string("Dedication");
        int contents = index.nextStringKey();
        index.string("Contents");
        return index.record().entry("00", 0x0F, 0, 2, dedication, 0).entry("01", 0x0F, 2, 2, contents, 0);
    }

    @Test
    void ncx_index_is_decoded_with_cncx_strings() throws Exception {
        IndexBuilder ncx = ncx();
        StructureNode root = MobiStructureLoader.build("book.mobi", new PalmDbBuilder()
                .record(new HeaderRecordBuilder().textRecordCount(1).textLength(4).ncxIndex(2).build())
                .record("text")
                .record(ncx.primary()).record(ncx.data(0)).record(ncx.cncx())
                .build());

        StructureNode section = child(root, "MOBI 6");
        assertThat(titles(section)).containsExactly("Record 0", "Text Records (1)", "NCX Index (records 2\u20134)");
        StructureNode index = child(section, "NCX Index (records 2\u20134)");
        assertThat(titles(index)).containsExactly("Entries (2)", "Record 2 — INDX", "Record 3 — INDX", "Record 4 — CNCX");
        assertThat(titles(child(index, "Record 2 — INDX"))).containsExactly("Record Layout");
        assertThat(titles(child(index, "Record 4 — CNCX"))).containsExactly("Strings (2)");

        TableContent entries = (TableContent) child(index, "Entries (2)").content();
        assertThat(entries.columns()).containsExactly("#", "Entry", "Text Offset (tag 1)", "Text Length (tag 2)",
                "Label (tag 3)", "Depth (tag 4)");
        assertThat(entries.rows()).containsExactly(
                List.of("0", "00", "0", "2", "\"Dedication\"", "0"),
                List.of("1", "01", "2", "2", "\"Contents\"", "0"));

        TableContent list = (TableContent) child(root, "Record List (5)").content();
        assertThat(list.rows()).extracting(row -> row.getLast())
                .containsExactly("MOBI headers", "Text", "INDX", "INDX", "CNCX");
    }

    @Test
    void dictionary_headwords_are_decoded_with_character_table() throws Exception {
        int[][] tags = { { 1, 1, 0x01, 0 }, { 22, 1, 0x02, 0 }, { 0, 0, 0, 1 } };
        var ortho = new IndexBuilder().tags(tags).dictionary("dic", 0, 'a', 'b')
                .record().entry("ab", 0x01, 0).entry("ba", 0x02, 0);
        StructureNode root = MobiStructureLoader.build("dict.mobi", new PalmDbBuilder()
                .record(new HeaderRecordBuilder().textRecordCount(1).textLength(4).orthographicIndex(2).build())
                .record("text")
                .record(ortho.primary()).record(ortho.data(0))
                .build());

        StructureNode index = child(child(root, "MOBI 6"), "Orthographic Index (records 2\u20133)");
        assertThat(titles(index)).containsExactly("Entries (2)", "Character Table (3)", "Record 2 — INDX", "Record 3 — INDX");
        TableContent entries = (TableContent) child(index, "Entries (2)").content();
        assertThat(entries.columns()).containsExactly("#", "Headword", "Text Offset (tag 1)", "Refers to Entry (tag 22)");
        assertThat(entries.rows()).containsExactly(List.of("0", "ab", "0", ""), List.of("1", "ba", "", "0 (ab)"));
        assertThat(((TableContent) child(index, "Character Table (3)").content()).rows())
                .extracting(row -> row.getLast()).containsExactly("", "a", "b");
    }

    /** An entry whose name is the bytes of an inflection rule, with no tags. */
    private static byte[] ruleEntry(int... rule) {
        byte[] out = new byte[rule.length + 2];
        out[0] = (byte) rule.length;
        for (int i = 0; i < rule.length; i++) out[i + 1] = (byte) rule[i];
        return out; // control byte 0
    }

    @Test
    void headwords_show_the_forms_of_their_inflection_groups() throws Exception {
        // Inflection index: rules 0 and 1, groups 2 and 3 (name/rule pairs: tag 5 mask 0x03, tag 26 mask 0x0C).
        int[][] inflTags = { { 5, 1, 0x03, 0 }, { 26, 1, 0x0C, 0 }, { 0, 0, 0, 1 } };
        var infl = new IndexBuilder().tags(inflTags).string("").record()
                .rawEntry("en", ruleEntry(0x02, 'n', 'e'))                        // insert "en" at the end
                .rawEntry("us>en", ruleEntry(0x03, 's', 'u', 0x02, 'n', 'e'))     // "us" -> "en"
                .entry("", 0x0F, 2, 2, 0, 0, 1, 0)                                 // byte counts, then names "", "" and rules 1, 0
                .entry("", 0x05, 0, 1);                                            // name ""; rule 1
        int[][] orthTags = { { 1, 1, 0x01, 0 }, { 42, 1, 0x02, 0 }, { 0, 0, 0, 1 } };
        var ortho = new IndexBuilder().tags(orthTags).record()
                .entry("Bad", 0x03, 0, 3).entry("Zyklus", 0x03, 0, 2);
        StructureNode root = MobiStructureLoader.build("dict.mobi", new PalmDbBuilder()
                .record(new HeaderRecordBuilder().textRecordCount(1).textLength(4).orthographicIndex(2).inflectionIndex(4).build())
                .record("text")
                .record(ortho.primary()).record(ortho.data(0))
                .record(infl.primary()).record(infl.data(0)).record(infl.cncx())
                .build());

        StructureNode section = child(root, "MOBI 6");
        TableContent headwords = (TableContent) child(child(section, "Orthographic Index (records 2\u20133)"), "Entries (2)").content();
        assertThat(headwords.rows()).containsExactly(
                List.of("0", "Bad", "0", "3: (1 rule not applicable)"),
                List.of("1", "Zyklus", "0", "2: Zyklen, Zyklusen"));

        TableContent rules = (TableContent) child(child(section, "Inflection Index (records 4\u20136)"), "Entries (4)").content();
        assertThat(rules.columns()).containsExactly("#", "Rule", "Inflection Names (tag 5)", "Rules (tag 26)");
        assertThat(rules.rows()).containsExactly(
                List.of("0", "end: insert \"en\"", "", ""),
                List.of("1", "end: delete \"us\", insert \"en\"", "", ""),
                List.of("2", "", "\"\", \"\"", "1, 0"),
                List.of("3", "", "\"\"", "1"));
    }

    @Test
    void older_inflection_index_has_endings_in_a_string_record() throws Exception {
        int[][] tags = { { 7, 2, 0x03, 0 }, { 0, 0, 0, 1 } };
        var infl = new IndexBuilder().tags(tags).string("unused").record()
                .entry("\u00F6gel", 0x01, 4, 0)       // one (length, offset) pair: "ogel"
                .entry("s", 0x02, 0, 4, 1, 4);      // two pairs: "", "x"
        byte[] strings = { 'o', 'g', 'e', 'l', 'x', 0, 0, 0 };
        StructureNode root = MobiStructureLoader.build("dict.mobi", new PalmDbBuilder()
                .record(new HeaderRecordBuilder().textRecordCount(1).textLength(4).inflectionIndex(2).build())
                .record("text")
                .record(infl.primary()).record(infl.data(0)).record(strings)
                .build());

        StructureNode index = child(child(root, "MOBI 6"), "Inflection Index (records 2\u20134)");
        assertThat(titles(index)).containsExactly("Entries (2)", "Record 2 — INDX", "Record 3 — INDX", "Record 4 — Strings");
        TableContent entries = (TableContent) child(index, "Entries (2)").content();
        assertThat(entries.columns()).containsExactly("#", "Ending", "Base Endings (tag 7)");
        assertThat(entries.rows()).containsExactly(
                List.of("0", "\u00F6gel", "\"ogel\""),
                List.of("1", "s", "\"\", \"x\""));
        assertThat(((TableContent) child(child(index, "Record 4 — Strings"), "Strings (3)").content()).rows())
                .containsExactly(List.of("0", "4", "\"ogel\""), List.of("4", "0", "\"\""), List.of("4", "1", "\"x\""));
    }

    @Test
    void dictionary_indexes_without_header_field_are_found() throws Exception {
        int[][] orthTags = { { 1, 1, 0x01, 0 }, { 0, 0, 0, 1 } };
        var ortho = new IndexBuilder().tags(orthTags).record().entry("Bad", 0x01, 0).entry("Zyklus", 0x01, 4);
        int[][] keyTags = { { 38, 1, 0x03, 0 }, { 0, 0, 0, 1 } };
        var keys = new IndexBuilder().tags(keyTags).sixteenBitNames().record().entry("\u0004e", 0x03, 2, 1, 0);
        int[][] nameTags = { { 1, 1, 0x01, 0 }, { 0, 0, 0, 1 } };
        var names = new IndexBuilder().tags(nameTags).record().entry("dic", 0x01, 0);
        StructureNode root = MobiStructureLoader.build("dict.mobi", new PalmDbBuilder()
                .record(new HeaderRecordBuilder().textRecordCount(1).textLength(4).orthographicIndex(2).indexNames(6).build())
                .record("text")
                .record(ortho.primary()).record(ortho.data(0))
                .record(keys.primary()).record(keys.data(0))
                .record(names.primary()).record(names.data(0))
                .build());

        StructureNode section = child(root, "MOBI 6");
        StructureNode keyIndex = child(section, "Unreferenced Index (records 4\u20135)");
        assertThat(titles(keyIndex)).containsExactly("Entries (1)", "Record 4 \u2014 INDX", "Record 5 \u2014 INDX");
        TableContent keyEntries = (TableContent) child(keyIndex, "Entries (1)").content();
        assertThat(keyEntries.columns()).containsExactly("#", "Key", "Headwords (tag 38)");
        assertThat(keyEntries.rows()).containsExactly(List.of("0", "\\x04e", "1 (Zyklus), 0 (Bad)"));

        TableContent nameEntries = (TableContent) child(child(section, "Index Names (records 6\u20137)"), "Entries (1)").content();
        assertThat(nameEntries.columns()).containsExactly("#", "Index Name", "Tag 1");
        assertThat(nameEntries.rows()).containsExactly(List.of("0", "dic", "0"));
    }

    @Test
    void index_inconsistencies_are_reported() throws Exception {
        IndexBuilder ncx = ncx().totalCount(5);
        StructureNode root = MobiStructureLoader.build("book.mobi", new PalmDbBuilder()
                .record(new HeaderRecordBuilder().textRecordCount(1).textLength(4).ncxIndex(2).build())
                .record("text")
                .record(ncx.primary()).record(ncx.data(0)).record(ncx.cncx())
                .build());

        StructureNode index = child(child(root, "MOBI 6"), "NCX Index (records 2\u20134)");
        assertThat(titles(index)).contains("Error");
        assertThat(((EmptyContent) child(index, "Error").content()).message())
                .isEqualTo("The index has 2 entries, the primary INDX record says 5.");
    }

    @Test
    void broken_index_record_is_shown_as_error() throws Exception {
        IndexBuilder ncx = ncx();
        byte[] data = ncx.data(0);
        data[0] = 'X';
        StructureNode root = MobiStructureLoader.build("book.mobi", new PalmDbBuilder()
                .record(new HeaderRecordBuilder().textRecordCount(1).textLength(4).ncxIndex(2).build())
                .record("text")
                .record(ncx.primary()).record(data).record(ncx.cncx())
                .build());

        StructureNode index = child(child(root, "MOBI 6"), "NCX Index (records 2\u20134)");
        assertThat(titles(child(index, "Record 3 — INDX"))).containsExactly("Error");
    }

    @Test
    void index_pointer_outside_of_book_part_is_reported() throws Exception {
        StructureNode root = MobiStructureLoader.build("book.mobi", new PalmDbBuilder()
                .record(new HeaderRecordBuilder().textRecordCount(1).textLength(4).ncxIndex(7).build())
                .record("text").build());

        StructureNode header = child(child(root, "MOBI 6"), "Record 0");
        assertThat(((EmptyContent) child(header, "Error").content()).message())
                .endsWith("NCX Index points to record 7, outside of the book part.");
    }

    @Test
    void image_and_small_records_have_details() throws Exception {
        StructureNode root = MobiStructureLoader.build("book.mobi", new PalmDbBuilder()
                .record(new HeaderRecordBuilder().textRecordCount(1).textLength(4).build())
                .record("text")
                .record(JPEG)
                .record(OtherRecordsTest.FLIS)
                .record(new byte[] { (byte) 0xE9, (byte) 0x8E, 0x0D, 0x0A })
                .build());

        StructureNode section = child(root, "MOBI 6");
        StructureNode image = child(child(section, "Images (1)"), "Record 2 — JPEG");
        assertThat(titles(image)).containsExactly("Image");
        assertThat(((ImageContent) child(image, "Image").content()).format()).isEqualTo(ImageFormat.JPEG);
        assertThat(child(image, "Image").fileName()).hasValue("image00002.jpg");
        assertThat(image.fileName()).isEmpty();
        assertThat(titles(child(section, "Record 3 — FLIS"))).containsExactly("Record Layout");
        assertThat(titles(child(section, "Record 4 — EOF"))).containsExactly("Record Layout");
    }

    @Test
    void fdst_shows_the_text_of_each_flow() throws Exception {
        StructureNode root = MobiStructureLoader.build("book.azw3", new PalmDbBuilder()
                .record(new HeaderRecordBuilder().fileVersion(8).textRecordCount(1).textLength(4).fdstRecord(2).build())
                .record("<p>xp {}") // flow 0 "<p>x", flow 1 "p {}"
                .record(OtherRecordsTest.fdst(0, 4, 4, 8))
                .build());

        StructureNode fdst = child(child(root, "KF8"), "Record 2 — FDST");
        assertThat(titles(fdst)).containsExactly("Record Layout", "Flow 0 — HTML", "Flow 1 — CSS");
        assertThat(((TextContent) child(fdst, "Flow 1 — CSS").content()).text()).isEqualTo("p {}");
        assertThat(child(fdst, "Flow 1 — CSS").fileName()).hasValue("flow0001.css");
        assertThat(child(fdst, "Flow 0 — HTML").fileName()).isEmpty();
        assertThat(child(child(child(root, "KF8"), "Text Records (1)"), "Book Text").fileName()).isEmpty(); // all flows together
    }

    @Test
    void broken_small_record_shows_error() throws Exception {
        byte[] fdst = OtherRecordsTest.fdst(10, 5);
        StructureNode root = MobiStructureLoader.build("book.azw3", new PalmDbBuilder()
                .record(new HeaderRecordBuilder().fileVersion(8).textRecordCount(1).textLength(4).build())
                .record("text").record(fdst)
                .build());

        assertThat(titles(child(child(root, "KF8"), "Record 2 — FDST"))).containsExactly("Error");
    }

    @Test
    void boundary_record_has_its_marker() throws Exception {
        StructureNode root = MobiStructureLoader.build("book.mobi", new PalmDbBuilder()
                .record(new HeaderRecordBuilder().fileVersion(6).textRecordCount(1).textLength(4).build())
                .record("text")
                .record("BOUNDARY")
                .record(new HeaderRecordBuilder().fileVersion(8).textRecordCount(1).textLength(4).build())
                .record("text")
                .build());

        assertThat(titles(child(root, "Record 2 — BOUNDARY"))).containsExactly("Record Layout");
    }

    @Test
    void kf8_parts_are_rebuilt_from_skeleton_and_fragment_indexes() throws Exception {
        String skeleton = Kf8PartsTest.SKEL;
        String flow0 = skeleton + "<p>A</p>";
        var skeletons = new IndexBuilder().tags(new int[][] { { 1, 1, 0x03, 0 }, { 6, 2, 0x0C, 0 }, { 0, 0, 0, 1 } })
                .record().entry("SKEL0000000000", 0b0101, 1, 0, skeleton.length());
        var fragments = new IndexBuilder()
                .tags(new int[][] { { 2, 1, 0x01, 0 }, { 3, 1, 0x02, 0 }, { 4, 1, 0x04, 0 }, { 6, 2, 0x08, 0 }, { 0, 0, 0, 1 } })
                .string("P-//*[@aid='0']")
                .record().entry("%010d".formatted(Kf8PartsTest.BODY), 0x0F, 0, 0, 0, 0, 8);

        StructureNode root = MobiStructureLoader.build("book.azw3", new PalmDbBuilder()
                .record(new HeaderRecordBuilder().fileVersion(8).textRecordCount(1).textLength(flow0.length())
                        .skeletonIndex(2).fragmentIndex(4).build())
                .record(flow0) // ASCII text is a valid PalmDOC literal run
                .record(skeletons.primary()).record(skeletons.data(0))
                .record(fragments.primary()).record(fragments.data(0)).record(fragments.cncx())
                .build());

        StructureNode section = child(root, "KF8");
        assertThat(titles(section)).contains("XHTML Parts (1)");
        StructureNode parts = child(section, "XHTML Parts (1)");
        assertThat(titles(parts)).containsExactly("Part List", "part0000.html");
        assertThat(child(parts, "part0000.html").fileName()).hasValue("part0000.html");
        assertThat(((TextContent) child(parts, "part0000.html").content()).text())
                .isEqualTo("<html><body><p>A</p></body></html>");
    }
}
