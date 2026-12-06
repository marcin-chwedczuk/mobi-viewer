package pl.marcinchwedczuk.mobiviewer.domain.mobi;

import org.junit.jupiter.api.Test;
import pl.marcinchwedczuk.mobiviewer.domain.help.HelpCatalog;
import pl.marcinchwedczuk.mobiviewer.domain.io.InvalidFileException;
import pl.marcinchwedczuk.mobiviewer.domain.structure.Field;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class IndxRecordTest {
    private static IndxRecord primary(byte[] bytes, IndexKind kind) throws InvalidFileException {
        return IndxRecord.parsePrimary(ByteBuffer.wrap(bytes), 0, bytes.length, kind, StandardCharsets.UTF_8);
    }

    private static IndxRecord data(byte[] bytes, IndxRecord primary) throws InvalidFileException {
        return IndxRecord.parseData(ByteBuffer.wrap(bytes), 0, bytes.length, primary, StandardCharsets.UTF_8);
    }

    private static void assertFullyCovered(List<Field> fields, int length) {
        long expected = 0;
        for (Field f : fields) {
            assertThat(f.offset()).as("offset of %s", f.name()).isEqualTo(expected);
            expected += f.size();
        }
        assertThat(expected).isEqualTo(length);
    }

    @Test
    void primary_record_has_tags_and_record_descriptors() throws Exception {
        var index = new IndexBuilder().record().entry("00", 0x0F, 10, 20, 0, 0).entry("01", 0x0F, 30, 5, 3, 1);
        byte[] bytes = index.primary();
        IndxRecord primary = primary(bytes, IndexKind.NCX);

        assertThat(primary.isPrimary()).isTrue();
        assertThat(primary.controlByteCount()).isEqualTo(1);
        assertThat(primary.tags()).hasSize(5).last().extracting(IndxRecord.Tag::endFlag).isEqualTo(true);
        assertThat(primary.descriptors()).containsExactly(new IndxRecord.Descriptor("01", 2));
        assertThat(primary.header().totalCount()).isEqualTo(2);
        assertThat(primary.fields()).extracting(Field::name).contains(
                "TAGX", "TAGX Length", "Control Byte Count", "TAGX Entry 1", "TAGX Entry 5",
                "Index Record 1", "IDXT", "Index Record Offsets");
        assertThat(primary.fields()).filteredOn(f -> f.name().equals("TAGX Entry 3")).extracting(Field::value)
                .containsExactly("tag 3 (Label), 1 value per entry, mask 0x04");
        assertThat(primary.fields()).filteredOn(f -> f.name().equals("TAGX Entry 5")).extracting(Field::value)
                .containsExactly("end of control byte 1");
        assertFullyCovered(primary.fields(), bytes.length);
    }

    @Test
    void data_record_entries_are_decoded() throws Exception {
        var index = new IndexBuilder().record()
                .entry("00", 0x0F, 10, 300, 0, 0)
                .entry("01", 0x05, 1000, 7); // tags 1 and 3 only
        IndxRecord primary = primary(index.primary(), IndexKind.NCX);
        byte[] bytes = index.data(0);
        IndxRecord data = data(bytes, primary);

        assertThat(data.isPrimary()).isFalse();
        assertThat(data.entries()).extracting(IndxRecord.Entry::ident).containsExactly("00", "01");
        assertThat(data.entries().get(0).values()).isEqualTo(Map.of(1, List.of(10L), 2, List.of(300L), 3, List.of(0L), 4, List.of(0L)));
        assertThat(data.entries().get(1).values()).containsOnlyKeys(1, 3).containsEntry(1, List.of(1000L));
        assertThat(data.fields()).extracting(Field::name).contains("Entry Count", "Entry 1", "Entry 2", "IDXT", "Entry Offsets");
        assertThat(data.fields()).filteredOn(f -> f.name().equals("Entry 2")).extracting(Field::value)
                .containsExactly("\"01\" · 1: 1000 · 3: 7");
        assertFullyCovered(data.fields(), bytes.length);
    }

    @Test
    void multi_bit_masks_give_value_counts_or_byte_counts() throws Exception {
        // Like a skeleton index: tag 1 under mask 0x03, tag 6 (2 values per entry) under mask 0x0C.
        int[][] tags = { { 1, 1, 0x03, 0 }, { 6, 2, 0x0C, 0 }, { 0, 0, 0, 1 } };
        var index = new IndexBuilder().tags(tags).record()
                // 0b01 tag 1 once, 0b01xx tag 6 once (2 values)
                .entry("A", 0b0101, 5, 100, 200)
                // 0b0001 | 0b1100: tag 1 once; tag 6 has all mask bits set, so a byte count (3) follows
                .rawEntry("B", new byte[] { 1, 'B', 0b1101, (byte) 0x83, (byte) 0x85, 0x01, (byte) 0x80, (byte) 0x82 });
        IndxRecord primary = primary(index.primary(), IndexKind.SKELETON);
        IndxRecord data = data(index.data(0), primary);

        assertThat(data.entries().get(0).values()).isEqualTo(Map.of(1, List.of(5L), 6, List.of(100L, 200L)));
        assertThat(data.entries().get(1).values()).isEqualTo(Map.of(1, List.of(5L), 6, List.of(128L, 2L)));
    }

    @Test
    void padding_after_last_entry_is_shown() throws Exception {
        var index = new IndexBuilder().record().entry("00", 0x01, 1); // 5 bytes, then 3 bytes to align IDXT
        byte[] bytes = index.data(0);
        IndxRecord data = data(bytes, primary(index.primary(), IndexKind.NCX));

        assertThat(data.entries().getFirst().unused()).isEqualTo(3);
        assertThat(data.fields()).extracting(Field::name).containsSubsequence("Entry 1", "Padding", "IDXT");
        assertFullyCovered(data.fields(), bytes.length);
    }

    @Test
    void truncated_entry_is_an_error() throws Exception {
        var index = new IndexBuilder().record().rawEntry("00", new byte[] { 2, '0', '0', 0x0F, 0x01 });
        IndxRecord primary = primary(index.primary(), IndexKind.NCX);
        assertThatThrownBy(() -> data(index.data(0), primary)).hasMessage("Index entry 1 is truncated.");
    }

    @Test
    void tagx_end_markers_must_match_control_byte_count() throws Exception {
        byte[] bytes = new IndexBuilder().record().entry("0", 0x01, 1).primary();
        ByteBuffer.wrap(bytes).putInt(192 + 8, 2);
        assertThatThrownBy(() -> primary(bytes, IndexKind.NCX))
                .hasMessage("TAGX declares 2 control bytes, but has 1 end markers.");
    }

    @Test
    void idxt_outside_of_record_is_an_error() {
        byte[] bytes = new IndexBuilder().record().entry("0", 0x01, 1).primary();
        ByteBuffer.wrap(bytes).putInt(20, bytes.length);
        assertThatThrownBy(() -> primary(bytes, IndexKind.NCX)).hasMessageContaining("is outside of the INDX record");
    }

    @Test
    void wrong_identifier_is_an_error() {
        byte[] bytes = new IndexBuilder().record().primary();
        bytes[0] = 'X';
        assertThatThrownBy(() -> primary(bytes, IndexKind.NCX)).hasMessageStartingWith("Not an INDX record");
    }

    @Test
    void cncx_strings_have_keys_and_padding() throws Exception {
        byte[] bytes = new IndexBuilder().string("Dedication").string("Zażółć").cncx();
        CncxRecord cncx = CncxRecord.parse(ByteBuffer.wrap(bytes), 0, bytes.length, 1, StandardCharsets.UTF_8);

        assertThat(cncx.strings()).extracting(CncxRecord.Entry::text).containsExactly("Dedication", "Zażółć");
        assertThat(cncx.strings()).extracting(CncxRecord.Entry::key).containsExactly(0x10000L, 0x10000L + 11);
        assertThat(cncx.padding()).isEqualTo(bytes.length - 11 - 11);
        assertThat(cncx.table().rows().get(1)).containsExactly("11", Long.toString(0x10000 + 11), "10", "\"Zażółć\"");
    }

    @Test
    void truncated_cncx_string_is_an_error() {
        byte[] bytes = { (byte) 0x85, 'a', 'b' };
        assertThatThrownBy(() -> CncxRecord.parse(ByteBuffer.wrap(bytes), 0, bytes.length, 0, StandardCharsets.UTF_8))
                .hasMessageContaining("the string at offset 0 runs past the end of the record");
    }

    @Test
    void dictionary_index_has_name_and_names_decoded_with_ordt() throws Exception {
        // Codes: 0 unused, 1 'a', 2 'b', 3 'ä'; '€' is not in the table and is stored as U+20AC.
        var index = new IndexBuilder().dictionary("dic", 0, 'a', 'b', '\u00E4')
                .record().entry("ab", 0x01, 7).entry("b\u00E4a", 0x01, 8).entry("\u20AC", 0x01, 9);
        byte[] bytes = index.primary();
        IndxRecord primary = primary(bytes, IndexKind.ORTHOGRAPHIC);

        assertThat(primary.header().headerLength()).isEqualTo(195);
        assertThat(primary.header().name()).isEqualTo("dic");
        assertThat(primary.tags()).hasSize(5);
        assertThat(primary.descriptors()).containsExactly(new IndxRecord.Descriptor("\u20AC", 3));
        assertThat(primary.ordt()).hasValueSatisfying(o -> {
            assertThat(o.characters()).containsExactly(0, (int) 'a', (int) 'b', 0xE4);
            assertThat(o.sortValues()).containsExactly(0, 10, 20, 30);
            assertThat(o.table().rows().get(3)).containsExactly("3", "0x0003", "30", "U+00E4", "\u00E4");
        });
        assertThat(primary.fields()).extracting(Field::name).containsSubsequence(
                "Index Name Offset", "Index Name Length", "Unknown 0xBC", "Index Name", "TAGX",
                "IDXT", "Index Record Offsets", "ORDT1", "ORDT1 Values", "ORDT2", "ORDT2 Characters");
        assertThat(primary.fields()).filteredOn(f -> f.name().equals("Index Name")).extracting(Field::value)
                .containsExactly("\"dic\"");
        assertFullyCovered(primary.fields(), bytes.length);

        IndxRecord data = data(index.data(0), primary);
        assertThat(data.entries()).extracting(IndxRecord.Entry::ident).containsExactly("ab", "b\u00E4a", "\u20AC");
        assertThat(data.entries().get(1).values()).containsEntry(1, List.of(8L));
    }

    @Test
    void ligatures_are_codes_followed_by_their_second_letter() throws Exception {
        // Code 1 is 's'; code 2 has ORDT2 value 5: ß, followed by the code of its second letter, 's'.
        var index = new IndexBuilder().dictionary("dic", 0, 's', 5);
        index.record().rawEntry("ßs", new byte[] { 4, 0, 2, 0, 1, 0x01, (byte) 0x87 })
                .rawEntry("sß", new byte[] { 6, 0, 1, 0, 2, 0, 1, 0x01, (byte) 0x88 });
        IndxRecord primary = primary(index.primary(), IndexKind.ORTHOGRAPHIC);

        IndxRecord data = data(index.data(0), primary);
        assertThat(data.entries()).extracting(IndxRecord.Entry::ident).containsExactly("\u00DF", "s\u00DF");
    }

    @Test
    void section_after_ordt_tables_is_shown_by_its_name() throws Exception {
        byte[] spl = new byte[16];
        System.arraycopy("SPL1".getBytes(StandardCharsets.US_ASCII), 0, spl, 0, 4);
        byte[] bytes = new IndexBuilder().dictionary("headword", 0, 'a').trailer(spl).record().entry("a", 0x01, 1).primary();
        IndxRecord primary = primary(bytes, IndexKind.ORTHOGRAPHIC);

        assertThat(primary.fields().getLast().name()).isEqualTo("Unknown Section");
        assertThat(primary.fields().getLast().value()).isEqualTo("SPL1 section, 16 bytes (format not known)");
        assertFullyCovered(primary.fields(), bytes.length);
    }

    @Test
    void missing_ordt_table_is_an_error() {
        byte[] bytes = new IndexBuilder().dictionary("dic", 0, 'a').record().entry("a", 0x01, 1).primary();
        ByteBuffer.wrap(bytes).putInt(0xB0, 200); // ORDT2 offset pointing into the TAGX section
        assertThatThrownBy(() -> primary(bytes, IndexKind.ORTHOGRAPHIC))
                .hasMessage("The INDX header declares 2 ORDT entries, but there is no ORDT table at offset 200.");
    }

    @Test
    void help_entries_exist() {
        assertThat(HelpCatalog.load(IndxRecord.class, "Indx.help").fieldNames()).containsExactlyInAnyOrder(
                "Identifier", "Header Length", "Unknown 0x08", "Index Type", "Unknown 0x10", "IDXT Offset",
                "Index Record Count", "Entry Count", "Text Encoding", "Language", "Total Entry Count",
                "ORDT Offset", "LIGT Offset", "LIGT Count", "CNCX Record Count", "Unknown 0x38",
                "ORDT Count", "ORDT Entry Count", "ORDT1 Offset", "ORDT2 Offset", "Index Name Offset",
                "Index Name Length", "Unknown 0xBC", "Index Name", "ORDT1", "ORDT1 Values", "ORDT2", "ORDT2 Characters",
                "Unknown Section",
                "Unknown (rest of header)", "Unknown", "TAGX", "TAGX Length", "Control Byte Count", "TAGX Entry",
                "Index Record", "Entry", "Padding", "IDXT", "IDXT Offsets");
    }
}
