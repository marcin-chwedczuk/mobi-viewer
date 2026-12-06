package pl.marcinchwedczuk.mobiviewer.gui.detail.code;

import org.junit.jupiter.api.Test;
import pl.marcinchwedczuk.mobiviewer.domain.structure.TextLanguage;

import java.util.List;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

class HighlighterTest {
    /** Renders spans as text like {@code [tag:<p]} so expectations stay readable. */
    private static String render(String line, TextLanguage language) {
        List<Highlighter.Span> spans = Highlighter.spans(line, language);
        assertThat(spans.stream().mapToInt(Highlighter.Span::length).sum()).isEqualTo(line.length());
        var out = new StringBuilder();
        int pos = 0;
        for (var span : spans) {
            String part = line.substring(pos, pos + span.length());
            out.append(span.style().isEmpty() ? part : "[" + span.style() + ":" + part + "]");
            pos += span.length();
        }
        return out.toString();
    }

    @Test
    void html_tags_attributes_and_values() {
        assertThat(render("<p class=\"x\" id=a>Hi &amp; bye</p>", TextLanguage.HTML))
                .isEqualTo("[tag:<p] [attribute:class]=[value:\"x\"] [attribute:id]=[value:a][tag:>]Hi [entity:&amp;] bye[tag:</p>]");
    }

    @Test
    void html_comments_self_closing_tags_and_doctype() {
        assertThat(render("<!-- c --><br/><!DOCTYPE html>", TextLanguage.HTML))
                .isEqualTo("[comment:<!-- c -->][tag:<br/><!DOCTYPE] [attribute:html][tag:>]");
        assertThat(render("<mbp:pagebreak />", TextLanguage.HTML)).isEqualTo("[tag:<mbp:pagebreak] [tag:/>]");
    }

    @Test
    void stray_characters_stay_plain() {
        assertThat(render("a < b & c", TextLanguage.HTML)).isEqualTo("a < b & c");
        assertThat(render("<p title=\"unterminated", TextLanguage.HTML))
                .isEqualTo("[tag:<p] [attribute:title]=[value:\"unterminated]");
    }

    @Test
    void css_properties_comments_and_at_rules() {
        assertThat(render("  color: red; /* c */", TextLanguage.CSS)).isEqualTo("  [property:color]: red; [comment:/* c */]");
        assertThat(render("a:hover{font-family:\"X\"}", TextLanguage.CSS))
                .isEqualTo("a:hover{[property:font-family]:[value:\"X\"]}");
        assertThat(render("@font-face {", TextLanguage.CSS)).isEqualTo("[at-rule:@font-face] {");
    }

    @Test
    void plain_text_is_one_span() {
        assertThat(Highlighter.spans("<p>", TextLanguage.PLAIN)).containsExactly(new Highlighter.Span("", 3));
        assertThat(Highlighter.spans("", TextLanguage.HTML)).isEmpty();
    }

    @Test
    void neighbouring_spans_have_different_styles() {
        var spans = Highlighter.spans("<a href='x'>t</a><b>u</b>", TextLanguage.HTML);
        assertThat(spans.stream().map(Highlighter.Span::style).collect(Collectors.toList()))
                .doesNotContainSequence("tag", "tag");
    }
}
