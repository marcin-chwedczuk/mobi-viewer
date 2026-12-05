package pl.marcinchwedczuk.mobiviewer.gui.help;

import org.junit.jupiter.api.Test;
import pl.marcinchwedczuk.mobiviewer.gui.help.MiniHtml.Run;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class MiniHtmlTest {
    private static final char NBSP = (char) 0xA0;

    private static Run plain(String text) { return new Run(text, false, false, false); }

    @Test
    void plain_text_with_collapsed_whitespace() {
        assertThat(MiniHtml.parse("  Hello \n\t  world  "))
                .containsExactly(plain("Hello world"));
    }

    @Test
    void inline_styles() {
        assertThat(MiniHtml.parse("a <b>bold <i>both</i></b> <code>x</code><em>it</em>"))
                .containsExactly(
                        plain("a "),
                        new Run("bold ", true, false, false),
                        new Run("both", true, true, false),
                        plain(" "),
                        new Run("x", false, false, true),
                        new Run("it", false, true, false));
    }

    @Test
    void paragraphs_and_line_breaks() {
        assertThat(MiniHtml.parse("<p>First </p>\n  <p> Second<br/>line</p>"))
                .containsExactly(plain("First\n\nSecond\nline"));
    }

    @Test
    void lists() {
        assertThat(MiniHtml.parse("<p>Values:</p><ul><li>1 - none</li> <li>2 - <b>PalmDOC</b></li></ul>end"))
                .containsExactly(
                        plain("Values:\n\n• 1 - none\n• 2 - "),
                        new Run("PalmDOC", true, false, false),
                        plain("\n\nend"));
    }

    @Test
    void entities() {
        assertThat(MiniHtml.parse("&lt;b&gt; &amp; &#65;&#x42; &nbsp;x &bogus; &ndash;&mdash;&hellip;"))
                .containsExactly(plain("<b> & AB " + NBSP + "x &bogus; –—…"));
    }

    @Test
    void unsupported_tags_are_shown_as_text() {
        assertThat(MiniHtml.parse("<script>alert(1)</script> <a href=\"x\">link</a>"))
                .containsExactly(plain("<script>alert(1)</script> <a href=\"x\">link</a>"));
    }

    @Test
    void empty_input() {
        assertThat(MiniHtml.parse("")).isEqualTo(List.of());
        assertThat(MiniHtml.parse("<p> </p>")).isEqualTo(List.of());
    }
}
