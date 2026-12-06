package pl.marcinchwedczuk.mobiviewer.domain.mobi;

import org.junit.jupiter.api.Test;
import pl.marcinchwedczuk.mobiviewer.domain.help.HelpCatalog;
import pl.marcinchwedczuk.mobiviewer.domain.io.InvalidFileException;
import pl.marcinchwedczuk.mobiviewer.domain.structure.Field;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.List;
import java.util.zip.Deflater;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OtherRecordsTest {
    static final byte[] FLIS = HexFormat.of().parseHex(
            "464c4953" + "00000008" + "00410000" + "00000000" + "ffffffff" + "00010003" + "00000003" + "00000001" + "ffffffff");
    static final byte[] FCIS = HexFormat.of().parseHex(
            "4643495300000014000000100000000100000000" + "0009b9e7" + "00000000000000200000000800010001" + "00000000");

    private static ByteBuffer wrap(byte[] bytes) { return ByteBuffer.wrap(bytes); }

    private static void assertFullyCovered(List<Field> fields, int length) {
        long expected = 0;
        for (Field f : fields) {
            assertThat(f.offset()).as("offset of %s", f.name()).isEqualTo(expected);
            expected += f.size();
        }
        assertThat(expected).isEqualTo(length);
    }

    private static String value(List<Field> fields, String name) {
        return fields.stream().filter(f -> f.name().equals(name)).findFirst().orElseThrow().value();
    }

    @Test
    void flis_fields_are_unknown_words() throws Exception {
        List<Field> fields = SmallRecords.flis(wrap(FLIS), 0, FLIS.length);
        assertThat(fields).extracting(Field::name).containsExactly("Identifier", "Unknown 0x04", "Unknown 0x08",
                "Unknown 0x0C", "Unknown 0x10", "Unknown 0x14", "Unknown 0x18", "Unknown 0x1C", "Unknown 0x20");
        assertThat(value(fields, "Unknown 0x08")).isEqualTo("4,259,840 (0x00410000)");
        assertThat(fields).allSatisfy(f -> assertThat(f.helpHtml()).isNotBlank());
        assertFullyCovered(fields, FLIS.length);
    }

    @Test
    void fcis_text_length_is_compared_with_palmdoc_header() throws Exception {
        assertThat(value(SmallRecords.fcis(wrap(FCIS), 0, FCIS.length, 637415), "Text Length"))
                .isEqualTo("637,415 (same as PalmDOC Text Length)");
        assertThat(value(SmallRecords.fcis(wrap(FCIS), 0, FCIS.length, 1000), "Text Length"))
                .isEqualTo("637,415 (PalmDOC Text Length is 1,000)");
        assertFullyCovered(SmallRecords.fcis(wrap(FCIS), 0, FCIS.length, 0), FCIS.length);
    }

    @Test
    void wrong_identifier_is_an_error() {
        assertThatThrownBy(() -> SmallRecords.flis(wrap(FCIS), 0, FCIS.length)).hasMessage("Not a FLIS record.");
    }

    @Test
    void marker_records() throws Exception {
        byte[] eof = { (byte) 0xE9, (byte) 0x8E, 0x0D, 0x0A };
        assertThat(SmallRecords.eof(wrap(eof), 0, 4)).extracting(Field::name).containsExactly("End of File Marker");
        byte[] boundary = "BOUNDARY".getBytes();
        assertThat(value(SmallRecords.boundary(wrap(boundary), 0, 8), "Boundary Marker")).isEqualTo("\"BOUNDARY\"");
        assertThat(value(SmallRecords.padding(wrap(new byte[3]), 0, 3), "Padding")).isEqualTo("3 bytes, all 0x00");
    }

    @Test
    void datp_keeps_undocumented_data() throws Exception {
        byte[] datp = HexFormat.of().parseHex("444154500000000c010400b9");
        List<Field> fields = SmallRecords.datp(wrap(datp), 0, datp.length);
        assertThat(fields).extracting(Field::name).containsExactly("Identifier", "Unknown 0x04", "Data");
    }

    static byte[] fdst(long... bounds) {
        ByteBuffer b = ByteBuffer.allocate(12 + 4 * bounds.length).put("FDST".getBytes()).putInt(12).putInt(bounds.length / 2);
        for (long v : bounds) b.putInt((int) v);
        return b.array();
    }

    @Test
    void fdst_flows() throws Exception {
        byte[] bytes = fdst(0, 749352, 749352, 752251);
        FdstRecord fdst = FdstRecord.parse(wrap(bytes), 0, bytes.length);

        assertThat(fdst.flows()).containsExactly(new FdstRecord.Flow(0, 749352), new FdstRecord.Flow(749352, 752251));
        assertThat(value(fdst.fields(), "Flow 1")).isEqualTo("749,352–752,251 (2,899 bytes)");
        assertFullyCovered(fdst.fields(), bytes.length);
    }

    @Test
    void fdst_errors() {
        byte[] reversed = fdst(10, 5);
        assertThatThrownBy(() -> FdstRecord.parse(wrap(reversed), 0, reversed.length)).hasMessageContaining("ends (5) before it starts (10)");
        byte[] truncated = fdst(0, 5);
        ByteBuffer.wrap(truncated).putInt(8, 3);
        assertThatThrownBy(() -> FdstRecord.parse(wrap(truncated), 0, truncated.length)).hasMessageContaining("outside of the record");
    }

    static byte[] resc(String parameters, String xml, int padding) {
        byte[] p = parameters.getBytes(StandardCharsets.UTF_8), x = xml.getBytes(StandardCharsets.UTF_8);
        return ByteBuffer.allocate(16 + p.length + x.length + padding)
                .put("RESC".getBytes()).putInt(16).putInt(1).putInt(p.length).put(p).put(x).array();
    }

    @Test
    void resc_parameters_and_xml() throws Exception {
        byte[] bytes = resc("size=6&version=1&type=1", "<spine/>", 3);
        RescRecord resc = RescRecord.parse(wrap(bytes), 0, bytes.length);

        assertThat(resc.parameters()).isEqualTo("size=6&version=1&type=1");
        assertThat(resc.xml()).isEqualTo("<spine/>");
        assertThat(resc.fields()).extracting(Field::name).containsExactly("Identifier", "Header Length", "Unknown 0x08",
                "Parameters Length", "Parameters", "Resources XML", "Padding");
        assertFullyCovered(resc.fields(), bytes.length);
    }

    static byte[] font(byte[] fontFile, boolean zlib, byte[] key) {
        byte[] data = fontFile;
        if (zlib) {
            var deflater = new Deflater();
            deflater.setInput(fontFile);
            deflater.finish();
            var out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            while (!deflater.finished()) out.write(buf, 0, deflater.deflate(buf));
            data = out.toByteArray();
        }
        data = data.clone();
        if (key != null) {
            for (int i = 0; i < Math.min(FontRecord.OBFUSCATED_BYTES, data.length); i++) data[i] ^= key[i % key.length];
        }
        int keyLength = key == null ? 0 : key.length;
        int flags = (zlib ? FontRecord.FLAG_ZLIB : 0) | (key != null ? FontRecord.FLAG_XOR : 0);
        ByteBuffer b = ByteBuffer.allocate(24 + keyLength + data.length);
        b.put("FONT".getBytes()).putInt(fontFile.length).putInt(flags).putInt(24 + keyLength).putInt(keyLength).putInt(24);
        if (key != null) b.put(key);
        return b.put(data).array();
    }

    static byte[] trueTypeFile(int size) {
        byte[] file = new byte[size];
        ByteBuffer.wrap(file).putInt(0x00010000);
        for (int i = 4; i < size; i++) file[i] = (byte) (i * 7);
        return file;
    }

    @Test
    void font_is_deobfuscated_and_decompressed() throws Exception {
        byte[] ttf = trueTypeFile(5000);
        byte[] bytes = font(ttf, true, new byte[] { 0x11, 0x22, 0x33, 0x44, 0x55 });
        FontRecord font = FontRecord.parse(wrap(bytes), 0, bytes.length);

        assertThat(font.problem()).isEmpty();
        assertThat(font.font()).hasValueSatisfying(f -> assertThat(f).isEqualTo(ttf));
        assertThat(FontRecord.fontType(font.font().get())).isEqualTo("TrueType");
        assertThat(RecordDetails.fontExtension("TrueType")).isEqualTo("ttf");
        assertThat(RecordDetails.fontExtension("OpenType (CFF)")).isEqualTo("otf");
        assertThat(RecordDetails.fontExtension("unknown")).isEqualTo("bin");
        assertThat(font.fields()).extracting(Field::name).containsExactly("Identifier", "Decoded Size", "Flags",
                "Data Offset", "XOR Key Length", "XOR Key Offset", "XOR Key", "Font Data");
        assertThat(value(font.fields(), "Flags")).contains("zlib compressed").contains("XOR obfuscated");
        assertFullyCovered(font.fields(), bytes.length);
    }

    @Test
    void obfuscation_covers_only_the_first_1040_bytes() throws Exception {
        byte[] otf = trueTypeFile(3000);
        ByteBuffer.wrap(otf).putInt(0, 0x4F54544F); // OTTO
        byte[] bytes = font(otf, false, new byte[] { 0x5A });
        FontRecord font = FontRecord.parse(wrap(bytes), 0, bytes.length);

        assertThat(font.font()).hasValueSatisfying(f -> assertThat(f).isEqualTo(otf));
        assertThat(FontRecord.fontType(otf)).isEqualTo("OpenType (CFF)");
    }

    @Test
    void broken_font_data_is_a_problem_not_an_exception() throws Exception {
        byte[] bytes = font(trueTypeFile(100), true, null);
        bytes[24] ^= (byte) 0xFF; // corrupt the zlib header
        FontRecord font = FontRecord.parse(wrap(bytes), 0, bytes.length);

        assertThat(font.font()).isEmpty();
        assertThat(font.problem()).hasValueSatisfying(p -> assertThat(p).startsWith("The font data cannot be decompressed"));
    }

    @Test
    void font_size_mismatch_is_reported() throws Exception {
        byte[] bytes = font(trueTypeFile(100), false, null);
        ByteBuffer.wrap(bytes).putInt(4, 99);
        assertThat(FontRecord.parse(wrap(bytes), 0, bytes.length).problem())
                .hasValue("The decoded font has 100 bytes, the FONT header says 99.");
    }

    @Test
    void help_entries_exist() {
        assertThat(HelpCatalog.load(SmallRecords.class, "Flis.help").fieldNames()).containsExactlyInAnyOrder("Identifier", "Unknown");
        assertThat(HelpCatalog.load(SmallRecords.class, "Fcis.help").fieldNames()).containsExactlyInAnyOrder(
                "Identifier", "Unknown 0x04", "Unknown 0x08", "Unknown 0x0C", "Unknown 0x10", "Text Length", "Unknown");
        assertThat(HelpCatalog.load(SmallRecords.class, "Datp.help").fieldNames()).containsExactlyInAnyOrder(
                "Identifier", "Unknown 0x04", "Data");
        assertThat(HelpCatalog.load(SmallRecords.class, "Markers.help").fieldNames()).containsExactlyInAnyOrder(
                "Boundary Marker", "End of File Marker", "Padding", "Unknown");
        assertThat(HelpCatalog.load(FdstRecord.class, "Fdst.help").fieldNames()).containsExactlyInAnyOrder(
                "Identifier", "Flow Table Offset", "Flow Count", "Flow", "Unknown", "Padding");
        assertThat(HelpCatalog.load(RescRecord.class, "Resc.help").fieldNames()).containsExactlyInAnyOrder(
                "Identifier", "Header Length", "Unknown 0x08", "Parameters Length", "Unknown", "Parameters",
                "Resources XML", "Padding");
        assertThat(HelpCatalog.load(FontRecord.class, "Font.help").fieldNames()).containsExactlyInAnyOrder(
                "Identifier", "Decoded Size", "Flags", "Data Offset", "XOR Key Length", "XOR Key Offset", "Unknown",
                "XOR Key", "Font Data");
    }
}
