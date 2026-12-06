package pl.marcinchwedczuk.mobiviewer.gui.detail;

import javafx.scene.Node;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;

import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * "Copy Cell Value" and "Copy Row" for a table: a context menu on the clicked cell, and
 * Shortcut+C to copy the selected row. Rows are copied as tab separated values.
 */
public final class TableCopy<T> {
    private static final KeyCombination COPY = new KeyCodeCombination(KeyCode.C, KeyCombination.SHORTCUT_DOWN);

    private final Map<TableColumn<T, ?>, Function<T, String>> copiedText;
    private TableColumn<T, ?> clickedColumn;
    private int clickedRow = -1;

    private final Consumer<String> clipboard;

    private TableCopy(Map<TableColumn<T, ?>, Function<T, String>> copiedText, Consumer<String> clipboard) {
        this.copiedText = copiedText;
        this.clipboard = clipboard;
    }

    public static <T> void install(TableView<T> table) {
        install(table, Map.of());
    }

    /** @param copiedText for columns whose cells show a shortened value: the full text to copy */
    public static <T> void install(TableView<T> table, Map<TableColumn<T, ?>, Function<T, String>> copiedText) {
        install(table, copiedText, TableCopy::toSystemClipboard);
    }

    /** @param clipboard receives the copied text */
    public static <T> void install(TableView<T> table, Map<TableColumn<T, ?>, Function<T, String>> copiedText,
                                   Consumer<String> clipboard) {
        new TableCopy<>(copiedText, clipboard).attach(table);
    }

    @SuppressWarnings("unchecked")
    private void attach(TableView<T> table) {
        MenuItem copyCell = new MenuItem("Copy Cell Value");
        MenuItem copyRow = new MenuItem("Copy Row");
        copyCell.setOnAction(e -> {
            if (clickedColumn != null && clickedRow >= 0) put(cellText(table, clickedColumn, clickedRow));
        });
        copyRow.setOnAction(e -> {
            if (clickedRow >= 0) put(rowText(table, clickedRow));
        });
        ContextMenu menu = new ContextMenu(copyCell, copyRow);

        table.addEventFilter(ContextMenuEvent.CONTEXT_MENU_REQUESTED, e -> {
            TableCell<?, ?> cell = cellAt(e.getPickResult().getIntersectedNode());
            if (cell == null || cell.isEmpty() || cell.getIndex() < 0 || cell.getIndex() >= table.getItems().size()) {
                clickedColumn = null;
                clickedRow = table.getSelectionModel().getSelectedIndex();
            } else {
                clickedColumn = (TableColumn<T, ?>) cell.getTableColumn();
                clickedRow = cell.getIndex();
                table.getSelectionModel().clearAndSelect(clickedRow);
            }
            copyCell.setDisable(clickedColumn == null);
            copyRow.setDisable(clickedRow < 0);
        });
        table.setContextMenu(menu);

        table.setOnKeyPressed(e -> {
            int row = table.getSelectionModel().getSelectedIndex();
            if (COPY.match(e) && row >= 0) {
                put(rowText(table, row));
                e.consume();
            }
        });
    }

    private static TableCell<?, ?> cellAt(Node node) {
        for (Node n = node; n != null; n = n.getParent()) {
            if (n instanceof TableCell<?, ?> cell) return cell;
            if (n instanceof TableView<?>) return null;
        }
        return null;
    }

    /** The text of a cell, as given by its column (not as drawn), or the full text given for the column. */
    String cellText(TableView<T> table, TableColumn<T, ?> column, int row) {
        Function<T, String> full = copiedText.get(column);
        if (full != null) return full.apply(table.getItems().get(row));
        Object value = column.getCellData(row);
        return value == null ? "" : value.toString();
    }

    /** The visible columns of a row, separated by tabs. */
    String rowText(TableView<T> table, int row) {
        List<TableColumn<T, ?>> columns = table.getVisibleLeafColumns();
        return columns.stream().map(c -> cellText(table, c, row)).collect(Collectors.joining("\t"));
    }

    private void put(String text) {
        clipboard.accept(text);
    }

    private static void toSystemClipboard(String text) {
        ClipboardContent content = new ClipboardContent();
        content.putString(text);
        Clipboard.getSystemClipboard().setContent(content);
    }
}
