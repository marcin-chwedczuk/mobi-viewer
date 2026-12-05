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
        assertThat(vm.info()).isEqualTo("HTML \u00B7 2 lines \u00B7 17 characters");
    }

    @Test
    void long_lines_are_wrapped_by_default() {
        var vm = new CodeViewModel(new TextContent("x".repeat(CodeViewModel.LONG_LINE + 1), TextLanguage.HTML));
        assertThat(vm.wrapTextProperty().get()).isTrue();
        assertThat(vm.info()).contains("1 line \u00B7");
    }
}
