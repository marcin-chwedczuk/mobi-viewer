package pl.marcinchwedczuk.mobiviewer.gui.detail.table;

import org.junit.jupiter.api.Test;
import pl.marcinchwedczuk.mobiviewer.domain.structure.TableContent;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;

import static org.assertj.core.api.Assertions.assertThat;

class TableDataViewModelTest {
    @Test
    void rows_with_records_can_be_opened() {
        List<Integer> visited = new ArrayList<>();
        var content = new TableContent(List.of("#"), List.of(List.of("0"), List.of("1")))
                .withRowRecords(List.of(OptionalInt.of(0), OptionalInt.empty()))
                .withHelp("<p>Records</p>");
        var vm = new TableDataViewModel(content, visited::add);

        assertThat(vm.canOpen(0)).isTrue();
        assertThat(vm.canOpen(1)).isFalse();
        assertThat(vm.canOpen(5)).isFalse();
        vm.open(0);
        vm.open(1);
        assertThat(visited).containsExactly(0);
        assertThat(vm.helpHtml()).isEqualTo("<p>Records</p>");
    }

    @Test
    void tables_without_help_say_so() {
        var vm = new TableDataViewModel(new TableContent(List.of("A"), List.of()));
        assertThat(vm.helpHtml()).isEqualTo(TableDataViewModel.NO_HELP);
        assertThat(vm.canOpen(0)).isFalse();
    }
}
