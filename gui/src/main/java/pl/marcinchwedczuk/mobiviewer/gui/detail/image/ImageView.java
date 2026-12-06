package pl.marcinchwedczuk.mobiviewer.gui.detail.image;

import javafx.fxml.FXML;
import javafx.geometry.Bounds;
import javafx.scene.Parent;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.image.Image;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.StackPane;
import pl.marcinchwedczuk.mobiviewer.gui.detail.DetailView;

/** Named after the view kind; not to be confused with {@link javafx.scene.image.ImageView}. */
public class ImageView implements DetailView<ImageViewModel> {
    @FXML private BorderPane root;
    @FXML private CheckBox fitToWindowCheckBox;
    @FXML private Label infoLabel;
    @FXML private ScrollPane scrollPane;
    @FXML private StackPane imageHolder;
    @FXML private javafx.scene.image.ImageView imageView;
    @FXML private Label problemLabel;

    private ImageViewModel viewModel;

    @FXML
    private void initialize() {
        // Keep the image centered when it is smaller than the viewport.
        scrollPane.viewportBoundsProperty().subscribe(bounds -> {
            imageHolder.setMinSize(bounds.getWidth(), bounds.getHeight());
            updateFit();
        });
        fitToWindowCheckBox.selectedProperty().subscribe(fit -> updateFit());
    }

    @Override
    public Parent root() { return root; }

    @Override
    public void bind(ImageViewModel newViewModel) {
        if (viewModel != null) {
            fitToWindowCheckBox.selectedProperty().unbindBidirectional(viewModel.fitToWindowProperty());
        }
        viewModel = newViewModel;

        imageView.setImage(newViewModel.image());
        infoLabel.setText(newViewModel.info());
        problemLabel.setText(newViewModel.problem().orElse(""));
        problemLabel.setVisible(newViewModel.problem().isPresent());
        fitToWindowCheckBox.selectedProperty().bindBidirectional(newViewModel.fitToWindowProperty());
        updateFit();
        scrollPane.setHvalue(0);
        scrollPane.setVvalue(0);
    }

    /** Fit to window only ever shrinks the image, small images are shown at 100%. */
    private void updateFit() {
        Image image = imageView.getImage();
        Bounds viewport = scrollPane.getViewportBounds();
        if (image == null || !fitToWindowCheckBox.isSelected()) {
            imageView.setFitWidth(0);
            imageView.setFitHeight(0);
        } else {
            imageView.setFitWidth(Math.min(image.getWidth(), viewport.getWidth()));
            imageView.setFitHeight(Math.min(image.getHeight(), viewport.getHeight()));
        }
    }
}
