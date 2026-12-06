package pl.marcinchwedczuk.mobiviewer.gui.detail.code;

import org.junit.jupiter.api.Test;
import pl.marcinchwedczuk.mobiviewer.domain.structure.TextContent;
import pl.marcinchwedczuk.mobiviewer.domain.structure.TextLanguage;

import static org.assertj.core.api.Assertions.assertThat;

class CodeViewModelTest {
    @Test
    void short_lines_are_not_wrapped() {
        var vm = new CodeViewModel(new TextContent("<p>a</p>\n<p>b</p>", TextLanguage.HTML));
        assertThat(vm.wrapTextProperty().get()).isFalse();
        assertThat(vm.infoProperty().get()).isEqualTo("HTML · 2 lines · 17 characters");
        assertThat(vm.displayTextProperty().get()).isEqualTo("<p>a</p>\n<p>b</p>");
    }

    @Test
    void long_lines_are_wrapped_by_default() {
        var vm = new CodeViewModel(new TextContent("x".repeat(CodeViewModel.LONG_LINE + 1), TextLanguage.HTML));
        assertThat(vm.wrapTextProperty().get()).isTrue();
        assertThat(vm.infoProperty().get()).contains("1 line ·");
    }

    @Test
    void html_is_shown_with_line_breaks_that_can_be_turned_off() {
        String html = "<html><head><title>T</title></head><body><p>a</p><p>b</p></body></html>";
        var vm = new CodeViewModel(new TextContent(html, TextLanguage.HTML));

        assertThat(vm.canFormat()).isTrue();
        assertThat(vm.displayTextProperty().get()).isEqualTo(
                "<html><head>\n<title>T</title></head>\n<body>\n<p>a</p>\n<p>b</p>\n</body>\n</html>");
        assertThat(vm.infoProperty().get()).isEqualTo("HTML · 1 line · 71 characters · shown as 7 lines");
        assertThat(vm.text()).isEqualTo(html);

        vm.formatHtmlProperty().set(false);
        assertThat(vm.displayTextProperty().get()).isEqualTo(html);
        assertThat(vm.infoProperty().get()).isEqualTo("HTML · 1 line · 71 characters");
    }

    @Test
    void css_is_not_formatted_but_overlong_lines_are_split() {
        String css = "a{}".repeat(DisplayText.MAX_LINE);
        var vm = new CodeViewModel(new TextContent(css, TextLanguage.CSS));

        assertThat(vm.canFormat()).isFalse();
        assertThat(vm.displayTextProperty().get().lines()).allMatch(l -> l.length() <= DisplayText.MAX_LINE);
        assertThat(vm.displayTextProperty().get().replace("\n", "")).isEqualTo(css);
    }
}
