package pl.marcinchwedczuk.mobiviewer.domain.mobi;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.nio.ByteBuffer;
import java.util.HexFormat;

import static org.assertj.core.api.Assertions.assertThat;

class RecordKindTest {
    @ParameterizedTest
    @CsvSource({
            "0, 00,                                   MOBI_HEADERS",
            "5, 000200000000000000000000000000004D4F4249,   MOBI_HEADERS",
            "5, 424F554E44415259,                     BOUNDARY",
            "5, E98E0D0A,                             EOF",
            "5, 00,                                   PADDING",
            "5, 0000,                                 PADDING",
            "5, FFD8FFE000104A464946,                 JPEG",
            "5, 89504E470D0A1A0A0000,                 PNG",
            "5, 474946383961,                         GIF",
            "5, 424D0E0000000000000000000000,         BMP",
            "5, 424D0000000000000000000000000000,     UNKNOWN",
            "5, 494E445800000000,                     INDX",
            "5, 464C4953,                             FLIS",
            "5, 464F4E54,                             FONT",
            "5, 3C68746D6C3E,                         UNKNOWN",
    })
    void detects_record_kind(int index, String hex, RecordKind expected) {
        ByteBuffer data = ByteBuffer.wrap(HexFormat.of().parseHex(hex));
        assertThat(RecordKind.detect(index, data)).isEqualTo(expected);
    }
}
