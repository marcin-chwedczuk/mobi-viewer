package pl.marcinchwedczuk.mobiviewer.gui.detail.code;

import javafx.fxml.FXML;
import javafx.scene.Parent;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.layout.BorderPane;
import pl.marcinchwedczuk.mobiviewer.gui.detail.DetailView;

public class CodeView implements DetailView<CodeViewModel> {
    @FXML private BorderPane root;
    @FXML private CheckBox wrapCheckBox;
    @FXML private Label infoLabel;
    @FXML private TextArea textArea;

    private CodeViewModel viewModel;

    @FXML
    private void initialize() {
        textArea.wrapTextProperty().bind(wrapCheckBox.selectedProperty());
    }

    @Override
    public Parent root() { return root; }

    @Override
    public void bind(CodeViewModel newViewModel) {
        if (viewModel != null) {
            wrapCheckBox.selectedProperty().unbindBidirectional(viewModel.wrapTextProperty());
        }
        viewModel = newViewModel;

        wrapCheckBox.selectedProperty().bindBidirectional(newViewModel.wrapTextProperty());
        infoLabel.setText(newViewModel.info());
        textArea.setText(newViewModel.text());
        textArea.positionCaret(0);
        textArea.setScrollTop(0);
    }
}
