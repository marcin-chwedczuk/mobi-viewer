package pl.marcinchwedczuk.mobiviewer.gui.detail.table;

import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.fxml.FXML;
import javafx.scene.Parent;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import pl.marcinchwedczuk.mobiviewer.gui.detail.DetailView;

import java.util.List;

public class TableDataView implements DetailView<TableDataViewModel> {
    @FXML private TableView<List<String>> root;

    @Override
    public Parent root() { return root; }

    @Override
    public void bind(TableDataViewModel viewModel) {
        root.getColumns().clear();
        for (int i = 0; i < viewModel.columns().size(); i++) {
            int index = i;
            var column = new TableColumn<List<String>, String>(viewModel.columns().get(i));
            column.setCellValueFactory(cell -> new ReadOnlyStringWrapper(cell.getValue().get(index)));
            column.setPrefWidth(140);
            root.getColumns().add(column);
        }
        root.setItems(viewModel.rows());
        root.scrollTo(0);
    }
}
