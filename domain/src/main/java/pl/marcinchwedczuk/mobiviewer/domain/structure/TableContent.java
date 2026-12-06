package pl.marcinchwedczuk.mobiviewer.domain.structure;

import java.util.List;
import java.util.Objects;
import java.util.OptionalInt;

/**
 * Tabular data, e.g. the PalmDB record list or EXTH records.
 *
 * @param helpHtml   description of the table and its columns in "mini HTML", empty when there is none
 * @param rowRecords for each row, the record it describes (the GUI lets the user go there); empty when rows
 *                   do not describe records
 */
public record TableContent(List<String> columns, List<List<String>> rows, String helpHtml, List<OptionalInt> rowRecords)
        implements NodeContent {
    public TableContent {
        columns = List.copyOf(columns);
        rows = rows.stream().map(List::copyOf).toList();
        Objects.requireNonNull(helpHtml, "helpHtml");
        rowRecords = List.copyOf(rowRecords);
        for (int i = 0; i < rows.size(); i++) {
            if (rows.get(i).size() != columns.size()) {
                throw new IllegalArgumentException(
                        "Row %d has %d cells, expected %d.".formatted(i, rows.get(i).size(), columns.size()));
            }
        }
        if (!rowRecords.isEmpty() && rowRecords.size() != rows.size()) {
            throw new IllegalArgumentException("%d row records for %d rows.".formatted(rowRecords.size(), rows.size()));
        }
    }

    public TableContent(List<String> columns, List<List<String>> rows) {
        this(columns, rows, "", List.of());
    }

    public TableContent withHelp(String html) {
        return new TableContent(columns, rows, html, rowRecords);
    }

    public TableContent withRowRecords(List<OptionalInt> records) {
        return new TableContent(columns, rows, helpHtml, records);
    }

    public OptionalInt rowRecord(int row) {
        return rowRecords.isEmpty() ? OptionalInt.empty() : rowRecords.get(row);
    }
}
