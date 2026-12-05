package pl.marcinchwedczuk.mobiviewer.domain.structure;

import java.util.List;

/** Tabular data, e.g. the PalmDB record list or EXTH records. */
public record TableContent(List<String> columns, List<List<String>> rows) implements NodeContent {
    public TableContent {
        columns = List.copyOf(columns);
        rows = rows.stream().map(List::copyOf).toList();
        for (int i = 0; i < rows.size(); i++) {
            if (rows.get(i).size() != columns.size()) {
                throw new IllegalArgumentException(
                        "Row %d has %d cells, expected %d.".formatted(i, rows.get(i).size(), columns.size()));
            }
        }
    }
}
