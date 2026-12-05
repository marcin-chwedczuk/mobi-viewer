package pl.marcinchwedczuk.mobiviewer.gui.detail.empty;

import javafx.fxml.FXML;
import javafx.scene.Parent;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import pl.marcinchwedczuk.mobiviewer.gui.detail.DetailView;

public class EmptyView implements DetailView<EmptyViewModel> {
    @FXML private StackPane root;
    @FXML private Label messageLabel;

    @Override
    public Parent root() { return root; }

    @Override
    public void bind(EmptyViewModel viewModel) {
        messageLabel.setText(viewModel.message());
    }
}
