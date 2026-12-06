package pl.marcinchwedczuk.mobiviewer.gui.detail.code;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class DisplayTextTest {
    @Test
    void breaks_after_block_tags_only() {
        assertThat(DisplayText.formatHtml("<p>a <b>b</b><br/>c</p><div>d</div><H2>e</H2>x"))
                .isEqualTo("<p>a <b>b</b><br/>\nc</p>\n<div>d</div>\n<H2>e</H2>\nx");
        assertThat(DisplayText.formatHtml("<body class=\"x\"><mbp:pagebreak /><idx:entry>w</idx:entry>"))
                .isEqualTo("<body class=\"x\">\n<mbp:pagebreak />\n<idx:entry>w</idx:entry>");
    }

    @Test
    void existing_line_breaks_are_kept_and_unchanged_text_is_returned_as_is() {
        String text = "<p>a</p>\n<p>b</p>\r\n<p>c</p>";
        assertThat(DisplayText.formatHtml(text)).isSameAs(text);
        String plain = "no tags here";
        assertThat(DisplayText.splitLongLines(plain, 100)).isSameAs(plain);
    }

    @Test
    void long_lines_are_split_after_tag_end_or_space() {
        assertThat(DisplayText.splitLongLines("<a><b>cdef", 8)).isEqualTo("<a><b>\ncdef");
        assertThat(DisplayText.splitLongLines("aaaa bbbbbbb", 8)).isEqualTo("aaaa \nbbbbbbb");
    }

    @Test
    void lines_without_break_points_are_cut_at_the_limit() {
        assertThat(DisplayText.splitLongLines("abcdefghij\nxy", 4)).isEqualTo("abcd\nefgh\nij\nxy");
    }

    @Test
    void surrogate_pairs_are_not_cut() {
        String text = "abc😀de";
        assertThat(DisplayText.splitLongLines(text, 4)).isEqualTo("abc\n😀de");
    }
}
