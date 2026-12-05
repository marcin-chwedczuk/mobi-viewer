package pl.marcinchwedczuk.mobiviewer.gui.detail.hex;

import javafx.fxml.FXML;
import javafx.scene.Parent;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.layout.BorderPane;
import pl.marcinchwedczuk.mobiviewer.gui.detail.DetailView;

public class HexView implements DetailView<HexViewModel> {
    @FXML private BorderPane root;
    @FXML private Label infoLabel;
    @FXML private Label headerLabel;
    @FXML private ListView<String> linesList;

    @Override
    public Parent root() { return root; }

    @Override
    public void bind(HexViewModel viewModel) {
        infoLabel.setText(viewModel.info());
        headerLabel.setText(viewModel.headerLine());
        linesList.setItems(viewModel.lines());
        linesList.scrollTo(0);
    }
}
