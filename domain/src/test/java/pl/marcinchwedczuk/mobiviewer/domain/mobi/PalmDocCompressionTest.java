package pl.marcinchwedczuk.mobiviewer.domain.mobi;

import org.junit.jupiter.api.Test;
import pl.marcinchwedczuk.mobiviewer.domain.io.InvalidFileException;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PalmDocCompressionTest {
    private static String decompress(String hex) throws InvalidFileException {
        return new String(PalmDocCompression.decompress(ByteBuffer.wrap(HexFormat.of().parseHex(hex))),
                StandardCharsets.ISO_8859_1);
    }

    @Test
    void literals() throws Exception {
        assertThat(decompress("414243")).isEqualTo("ABC");
        assertThat(decompress("00097F")).isEqualTo("\u0000\t\u007F");
    }

    @Test
    void literal_runs_copy_any_bytes() throws Exception {
        assertThat(decompress("03C180FF" + "41")).isEqualTo("Á\u0080ÿA");
    }

    @Test
    void space_plus_character() throws Exception {
        assertThat(decompress("41E2E3")).isEqualTo("A b c");
    }

    @Test
    void back_references() throws Exception {
        // "abc" + (distance 3, length 3) -> "abcabc"; 0x80 | distance << 3 | (length - 3)
        assertThat(decompress("616263" + "8018")).isEqualTo("abcabc");
        // overlapping copy: "a" + (distance 1, length 10) -> 11 x "a"
        assertThat(decompress("61" + "800F")).isEqualTo("a".repeat(11));
    }

    @Test
    void respects_buffer_position() throws Exception {
        ByteBuffer data = ByteBuffer.wrap(HexFormat.of().parseHex("FF414243"));
        data.position(1);
        assertThat(new String(PalmDocCompression.decompress(data), StandardCharsets.ISO_8859_1)).isEqualTo("ABC");
    }

    @Test
    void rejects_corrupted_data() {
        assertThatThrownBy(() -> decompress("8018")).isInstanceOf(InvalidFileException.class)
                .hasMessageContaining("distance 3");
        assertThatThrownBy(() -> decompress("41" + "80")).hasMessageContaining("second byte");
        assertThatThrownBy(() -> decompress("0541")).hasMessageContaining("literal run of 5 bytes");
    }
}
