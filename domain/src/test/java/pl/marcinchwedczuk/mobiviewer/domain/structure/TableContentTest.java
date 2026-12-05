package pl.marcinchwedczuk.mobiviewer.domain.structure;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TableContentTest {
    @Test
    void rejects_rows_with_wrong_number_of_cells() {
        assertThatThrownBy(() -> new TableContent(List.of("a", "b"), List.of(List.of("1"))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Row 0");
    }
}
