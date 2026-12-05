package pl.marcinchwedczuk.mobiviewer.domain.mobi;

import org.junit.jupiter.api.Test;
import pl.marcinchwedczuk.mobiviewer.domain.io.InvalidFileException;
import pl.marcinchwedczuk.mobiviewer.domain.structure.Field;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class HuffCdicTest {
    private static HuffRecord huff(byte[] bytes) throws InvalidFileException {
        return HuffRecord.parse(ByteBuffer.wrap(bytes), 0, bytes.length);
    }

    private static CdicRecord cdic(byte[] bytes, int firstPhrase) throws InvalidFileException {
        return CdicRecord.parse(ByteBuffer.wrap(bytes), 0, bytes.length, firstPhrase);
    }

    private static String decompress(HuffCdicDecoder decoder, byte[] data) throws InvalidFileException {
        return new String(decoder.decompress(ByteBuffer.wrap(data)), StandardCharsets.UTF_8);
    }

    @Test
    void huff_record_fields_and_tables() throws Exception {
        HuffRecord huff = huff(HuffCdicTestData.huff());

        assertThat(huff.fields()).extracting(Field::name).containsExactly(
                "Identifier", "Header Length", "Cache Table Offset", "Base Table Offset",
                "Cache Table Offset (LE)", "Base Table Offset (LE)",
                "Cache Table", "Base Table", "Cache Table (LE)", "Base Table (LE)");
        assertThat(huff.cacheTable().rows().getFirst()).containsExactly("0x00", "00000000", "2", "yes", "0x000003");
        assertThat(huff.baseTable().rows()).hasSize(32);
    }

    @Test
    void huff_record_rejects_wrong_identifier() {
        byte[] bytes = HuffCdicTestData.huff();
        bytes[0] = 'X';
        assertThatThrownBy(() -> huff(bytes)).hasMessageContaining("Not a HUFF record");
    }

    @Test
    void cdic_record_fields_and_phrases() throws Exception {
        CdicRecord cdic = cdic(HuffCdicTestData.cdic(), 0);

        assertThat(cdic.fields()).extracting(Field::name).containsExactly(
                "Identifier", "Header Length", "Phrase Count", "Code Bits", "Phrase Offsets", "Phrases");
        assertThat(cdic.phrases()).extracting(CdicRecord.Phrase::literal).containsExactly(true, true, true, false);
        assertThat(cdic.phraseTable().rows().get(2)).containsExactly("2", "14", "2", "literal", "\"cd\"");
    }

    @Test
    void cdic_record_holds_only_the_remaining_phrases() throws Exception {
        // 6 phrases in all, 4 per record: the second record holds 2 phrases but reserves room for 4 offsets.
        byte[] second = HuffCdicTestData.cdic(6, new byte[][] { "e".getBytes(), "f".getBytes(), {}, {} },
                new boolean[] { true, true, true, true });
        CdicRecord cdic = cdic(second, 4);

        assertThat(cdic.phrases()).extracting(CdicRecord.Phrase::index).containsExactly(4, 5);
        assertThat(cdic.fields()).extracting(Field::name).contains("Unused Offsets");
    }

    @Test
    void cdic_record_rejects_offset_inside_offset_table() {
        byte[] bytes = HuffCdicTestData.cdic();
        bytes[16] = 0;
        bytes[17] = 2;
        assertThatThrownBy(() -> cdic(bytes, 0)).hasMessageContaining("phrase 0 has invalid offset 2");
    }

    @Test
    void decompresses_literal_and_nested_phrases() throws Exception {
        var decoder = new HuffCdicDecoder(huff(HuffCdicTestData.huff()), List.of(cdic(HuffCdicTestData.cdic(), 0)));

        assertThat(decompress(decoder, HuffCdicTestData.COMPRESSED)).isEqualTo(HuffCdicTestData.DECOMPRESSED);
        assertThat(decompress(decoder, new byte[] { 0x00 })).isEqualTo("abab".repeat(4)); // cached expansion
        assertThat(decompress(decoder, new byte[0])).isEmpty();
    }

    @Test
    void phrase_referring_to_itself_is_an_error() throws Exception {
        byte[] bytes = HuffCdicTestData.cdic(4, new byte[][] { "a".getBytes(), "b".getBytes(), "c".getBytes(), { 0x00 } },
                new boolean[] { true, true, true, false });
        var decoder = new HuffCdicDecoder(huff(HuffCdicTestData.huff()), List.of(cdic(bytes, 0)));

        assertThatThrownBy(() -> decompress(decoder, new byte[] { 0x00 }))
                .isInstanceOf(InvalidFileException.class).hasMessageContaining("phrase 3 refers to itself");
    }

    @Test
    void code_outside_of_dictionary_is_an_error() throws Exception {
        byte[] bytes = HuffCdicTestData.cdic(3, new byte[][] { "a".getBytes(), "b".getBytes(), "c".getBytes() },
                new boolean[] { true, true, true });
        var decoder = new HuffCdicDecoder(huff(HuffCdicTestData.huff()), List.of(cdic(bytes, 0)));

        assertThatThrownBy(() -> decompress(decoder, new byte[] { 0x00 }))
                .hasMessageContaining("refers to phrase 3, the dictionary has 3");
    }
}
