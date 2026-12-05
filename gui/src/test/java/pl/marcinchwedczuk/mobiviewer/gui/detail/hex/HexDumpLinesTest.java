package pl.marcinchwedczuk.mobiviewer.gui.detail.hex;

import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class HexDumpLinesTest {
    @Test
    void formats_full_and_partial_lines() {
        byte[] bytes = "BOOKMOBI\u0000\u0001ÿabcdefghij".getBytes(StandardCharsets.ISO_8859_1);
        HexDumpLines lines = new HexDumpLines(0x4E, ByteBuffer.wrap(bytes));

        assertThat(lines).hasSize(2);
        assertThat(lines.get(0)).isEqualTo(
                "0000004E  42 4F 4F 4B 4D 4F 42 49  00 01 FF 61 62 63 64 65  |BOOKMOBI...abcde|");
        assertThat(lines.get(1)).isEqualTo(
                "0000005E  66 67 68 69 6A                                    |fghij|");
    }

    @Test
    void header_is_aligned_with_lines() {
        assertThat(HexDumpLines.headerLine()).isEqualTo(
                "Offset    00 01 02 03 04 05 06 07  08 09 0A 0B 0C 0D 0E 0F  ASCII");
        String line = new HexDumpLines(0, ByteBuffer.wrap(new byte[] { (byte) 0xAB })).get(0);
        assertThat(HexDumpLines.headerLine().indexOf(" 00 "))
                .isEqualTo(line.indexOf(" AB "));
        assertThat(HexDumpLines.headerLine().indexOf("ASCII"))
                .isEqualTo(line.indexOf("|"));
    }

    @Test
    void respects_buffer_position() {
        ByteBuffer buf = ByteBuffer.wrap(new byte[] { 1, 2, 3 });
        buf.position(2);
        assertThat(new HexDumpLines(0, buf).get(0)).startsWith("00000000  03 ");
    }

    @Test
    void empty_buffer_has_no_lines() {
        assertThat(new HexDumpLines(0, ByteBuffer.allocate(0))).isEmpty();
    }
}
