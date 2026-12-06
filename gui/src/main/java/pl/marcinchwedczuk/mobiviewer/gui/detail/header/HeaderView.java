package pl.marcinchwedczuk.mobiviewer.gui.detail.header;

import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.fxml.FXML;
import javafx.scene.Parent;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.text.TextFlow;
import javafx.util.Subscription;
import pl.marcinchwedczuk.mobiviewer.gui.detail.DetailView;
import pl.marcinchwedczuk.mobiviewer.gui.help.HelpRenderer;

import java.util.function.Function;

public class HeaderView implements DetailView<HeaderViewModel> {
    @FXML private SplitPane root;
    @FXML private TableView<FieldRow> fieldsTable;
    @FXML private TableColumn<FieldRow, String> offsetColumn;
    @FXML private TableColumn<FieldRow, String> nameColumn;
    @FXML private TableColumn<FieldRow, String> valueColumn;
    @FXML private TableColumn<FieldRow, String> rawColumn;
    @FXML private TextFlow helpFlow;

    private HeaderViewModel viewModel;
    private Subscription subscription = Subscription.EMPTY;

    @FXML
    private void initialize() {
        setUpColumn(offsetColumn, FieldRow::offset);
        setUpColumn(nameColumn, FieldRow::name);
        setUpColumn(valueColumn, FieldRow::value);
        valueColumn.setCellFactory(column -> new ValueCell());
        setUpColumn(rawColumn, FieldRow::raw);
        pl.marcinchwedczuk.mobiviewer.gui.detail.TableCopy.install(fieldsTable, java.util.Map.of(rawColumn, FieldRow::fullRaw));

        // Keep the help pane at its size when the window is resized.
        SplitPane.setResizableWithParent(root.getItems().get(1), false);

        fieldsTable.getSelectionModel().selectedItemProperty().subscribe(row -> {
            if (viewModel != null) viewModel.selectedFieldProperty().set(row);
        });
    }

    /** Shows values of fields that point to a record as links to it. */
    private final class ValueCell extends TableCell<FieldRow, String> {
        private final Hyperlink link = new Hyperlink();

        ValueCell() {
            link.setOnAction(e -> {
                FieldRow row = getTableRow() == null ? null : getTableRow().getItem();
                if (row != null && viewModel != null) viewModel.follow(row);
            });
        }

        @Override
        protected void updateItem(String value, boolean empty) {
            super.updateItem(value, empty);
            FieldRow row = empty || getTableRow() == null ? null : getTableRow().getItem();
            if (row != null && row.target().isPresent()) {
                link.setText(value);
                link.setVisited(false);
                setText(null);
                setGraphic(link);
            } else {
                setText(empty ? null : value);
                setGraphic(null);
            }
        }
    }

    private static void setUpColumn(TableColumn<FieldRow, String> column, Function<FieldRow, String> getter) {
        column.setCellValueFactory(cell -> new ReadOnlyStringWrapper(getter.apply(cell.getValue())));
    }

    @Override
    public Parent root() { return root; }

    @Override
    public void bind(HeaderViewModel newViewModel) {
        subscription.unsubscribe();
        viewModel = null; // do not push the selection reset below into the new view model

        fieldsTable.setItems(newViewModel.fields());
        viewModel = newViewModel;

        // Restore the previous selection, or select the first field so that its help is visible.
        FieldRow selected = newViewModel.selectedFieldProperty().get();
        if (selected != null) {
            fieldsTable.getSelectionModel().select(selected);
        } else {
            fieldsTable.getSelectionModel().selectFirst();
        }
        fieldsTable.scrollTo(Math.max(0, fieldsTable.getSelectionModel().getSelectedIndex()));

        subscription = newViewModel.helpHtmlProperty().subscribe(html -> HelpRenderer.render(html, helpFlow));
    }
}
