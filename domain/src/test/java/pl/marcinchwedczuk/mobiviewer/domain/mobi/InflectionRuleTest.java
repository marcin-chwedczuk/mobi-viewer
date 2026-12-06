package pl.marcinchwedczuk.mobiviewer.domain.mobi;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class InflectionRuleTest {
    private static byte[] rule(int... bytes) {
        byte[] out = new byte[bytes.length];
        for (int i = 0; i < bytes.length; i++) out[i] = (byte) bytes[i];
        return out;
    }

    @Test
    void bytes_at_the_end_are_stored_in_reverse() {
        byte[] en = rule(0x02, 'n', 'e');
        assertThat(InflectionRule.apply("jährig", en)).hasValue("jährigen");
        assertThat(InflectionRule.describe(en)).isEqualTo("end: insert \"en\"");
    }

    @Test
    void delete_then_insert_at_the_end() {
        byte[] zyklen = rule(0x03, 's', 'u', 0x02, 'n', 'e');
        assertThat(InflectionRule.apply("Zyklus", zyklen)).hasValue("Zyklen");
        assertThat(InflectionRule.describe(zyklen)).isEqualTo("end: delete \"us\", insert \"en\"");

        // From PONS: inserting first, then deleting before the inserted bytes.
        byte[] planat = rule(0x02, 0x74, 0x61, 0x03, 0x6E, 0x65, 0x74, 0x65);
        assertThat(InflectionRule.apply("planeten", planat)).hasValue("planat");
        assertThat(InflectionRule.describe(planat)).isEqualTo("end: insert \"at\", delete \"eten\"");
    }

    @Test
    void multibyte_characters_are_inserted_as_utf8() {
        byte[] umlaut = rule(0x03, 'a', 0x02, 0xA4, 0xC3); // "a" -> "ä" (C3 A4, stored reversed)
        assertThat(InflectionRule.apply("Bad", rule(0x03, 'd', 'a', 0x02, 'd', 0xA4, 0xC3))).hasValue("Bäd");
        assertThat(InflectionRule.describe(umlaut)).isEqualTo("end: delete \"a\", insert \"ä\"");
    }

    @Test
    void cursor_moves_back_from_the_end() {
        byte[] zu = rule(0x10, 0x02, 'u', 'z'); // back 6
        assertThat(InflectionRule.apply("anfangen", zu)).hasValue("anzufangen");
        assertThat(InflectionRule.describe(zu)).isEqualTo("end: back 6, insert \"zu\"");
    }

    @Test
    void consecutive_cursor_moves_are_added_up() {
        byte[] zu = rule(0x12, 0x0B, 0x02, 'u', 'z'); // back 8, back 1 (from PONS)
        assertThat(InflectionRule.describe(zu)).isEqualTo("end: back 9, insert \"zu\"");
        assertThat(InflectionRule.apply("abschneiden", zu)).hasValue("abzuschneiden");
    }

    @Test
    void bytes_at_the_start_are_in_order() {
        byte[] ge = rule(0x01, 'g', 'e');
        assertThat(InflectionRule.apply("macht", ge)).hasValue("gemacht");
        assertThat(InflectionRule.describe(ge)).isEqualTo("start: insert \"ge\"");
        assertThat(InflectionRule.apply("unklar", rule(0x04, 'u', 'n'))).hasValue("klar");
    }

    @Test
    void rules_that_do_not_fit_the_word_give_nothing() {
        assertThat(InflectionRule.apply("Haus", rule(0x03, 'x'))).isEmpty();
        assertThat(InflectionRule.apply("Haus", rule('x'))).isEmpty();           // no mode yet
        assertThat(InflectionRule.apply("ab", rule(0x13, 0x02, 'x'))).isEmpty(); // back 9 in a 2-byte word
    }

    @Test
    void empty_and_invalid_rules() {
        assertThat(InflectionRule.apply("Haus", rule())).hasValue("Haus");
        assertThat(InflectionRule.describe(rule())).isEqualTo("(no change)");
        assertThat(InflectionRule.describe(rule(0x00, 0x05))).isEqualTo("rule 00 05");
        assertThat(InflectionRule.describe(rule('x'))).isEqualTo("rule 78");
    }
}
