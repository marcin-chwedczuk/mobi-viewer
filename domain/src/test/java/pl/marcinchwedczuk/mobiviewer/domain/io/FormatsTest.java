package pl.marcinchwedczuk.mobiviewer.domain.io;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class FormatsTest {
    @Test
    void palm_dates() {
        assertThat(Formats.palmDate(0)).isEqualTo("0 (not set)");
        assertThat(Formats.palmDate(0x6904_2A1CL)).isEqualTo("2025-10-31 03:16:44 UTC (Unix epoch)");
        // 2004-01-01 00:00:00 UTC as seconds since 1904-01-01
        assertThat(Formats.palmDate(3_155_760_000L)).isEqualTo("2004-01-01 00:00:00 UTC (Palm OS epoch)");
    }

    @Test
    void flags() {
        String[] names = { "A", "B", null, "D" };
        assertThat(Formats.flags16(0, names)).isEqualTo("0x0000");
        assertThat(Formats.flags16(0b1011, names)).isEqualTo("0x000B (A, B, D)");
        assertThat(Formats.flags16(0x8004, names)).isEqualTo("0x8004 (unknown 0x8004)");
    }

    @Test
    void strings() {
        assertThat(Formats.zeroTerminated(new byte[] { 'a', 'b', 0, 'c' }, Formats.CP1252)).isEqualTo("ab");
        assertThat(Formats.fourCC(new byte[] { 'B', 'O', 1, 'K' })).isEqualTo("\"BO\\x01K\"");
    }
}
