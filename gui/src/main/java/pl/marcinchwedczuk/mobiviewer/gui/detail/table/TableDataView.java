package pl.marcinchwedczuk.mobiviewer.gui.detail.table;

import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.fxml.FXML;
import javafx.scene.Parent;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.input.MouseButton;
import javafx.scene.text.TextFlow;
import pl.marcinchwedczuk.mobiviewer.gui.detail.DetailView;
import pl.marcinchwedczuk.mobiviewer.gui.help.HelpRenderer;

import java.util.List;

public class TableDataView implements DetailView<TableDataViewModel> {
    @FXML private SplitPane root;
    @FXML private TableView<List<String>> table;
    @FXML private TextFlow helpFlow;

    private TableDataViewModel viewModel;

    @FXML
    private void initialize() {
        SplitPane.setResizableWithParent(root.getItems().get(1), false);
        pl.marcinchwedczuk.mobiviewer.gui.detail.TableCopy.install(table);
        table.setRowFactory(t -> {
            TableRow<List<String>> row = new TableRow<>();
            row.setOnMouseClicked(e -> {
                if (e.getButton() == MouseButton.PRIMARY && e.getClickCount() == 2 && !row.isEmpty() && viewModel != null) {
                    viewModel.open(row.getIndex());
                }
            });
            return row;
        });
    }

    @Override
    public Parent root() { return root; }

    @Override
    public void bind(TableDataViewModel viewModel) {
        this.viewModel = viewModel;
        table.getColumns().clear();
        for (int i = 0; i < viewModel.columns().size(); i++) {
            int index = i;
            var column = new TableColumn<List<String>, String>(viewModel.columns().get(i));
            column.setCellValueFactory(cell -> new ReadOnlyStringWrapper(cell.getValue().get(index)));
            column.setPrefWidth(140);
            table.getColumns().add(column);
        }
        table.setItems(viewModel.rows());
        table.scrollTo(0);
        HelpRenderer.render(viewModel.helpHtml(), helpFlow);
    }
}
