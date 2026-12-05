package pl.marcinchwedczuk.mobiviewer.gui.detail.header;

import org.junit.jupiter.api.Test;
import pl.marcinchwedczuk.mobiviewer.domain.structure.Field;
import pl.marcinchwedczuk.mobiviewer.domain.structure.HeaderContent;

import java.nio.ByteBuffer;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class HeaderViewModelTest {
    private final HeaderViewModel vm = new HeaderViewModel(new HeaderContent(List.of(
            new Field("Compression", 0xCC0, ByteBuffer.wrap(new byte[] { 0, 2 }), "2 (PalmDOC)", "<p>Compression</p>"),
            new Field("Unknown", 0xCC2, ByteBuffer.wrap(new byte[20]), "", ""))));

    @Test
    void formats_fields_for_display() {
        assertThat(vm.fields()).first().isEqualTo(
                new FieldRow("00000CC0", "Compression", "2 (PalmDOC)", "00 02", "<p>Compression</p>"));
        assertThat(vm.fields().get(1).raw())
                .isEqualTo("00 ".repeat(FieldRow.MAX_RAW_BYTES).trim() + " …");
    }

    @Test
    void help_follows_selected_field() {
        assertThat(vm.helpHtmlProperty().get()).isEqualTo(HeaderViewModel.NO_SELECTION_HELP);

        vm.selectedFieldProperty().set(vm.fields().get(0));
        assertThat(vm.helpHtmlProperty().get()).isEqualTo("<p>Compression</p>");

        vm.selectedFieldProperty().set(vm.fields().get(1));
        assertThat(vm.helpHtmlProperty().get()).isEqualTo(HeaderViewModel.NO_HELP);
    }
}
