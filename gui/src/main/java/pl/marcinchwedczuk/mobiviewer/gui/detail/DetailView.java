package pl.marcinchwedczuk.mobiviewer.gui.detail;

import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;

import java.io.IOException;
import java.io.UncheckedIOException;

/**
 * A details-pane view. One instance per view kind is created and reused:
 * {@link #bind(DetailViewModel)} switches it to another view model.
 */
public interface DetailView<VM extends DetailViewModel> {
    Parent root();

    void bind(VM viewModel);

    /** Loads {@code <ControllerClass>.fxml} placed next to the controller class. */
    static <V extends DetailView<?>> V load(Class<V> controllerClass) {
        var loader = new FXMLLoader(controllerClass.getResource(controllerClass.getSimpleName() + ".fxml"));
        try {
            loader.load();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return controllerClass.cast(loader.getController());
    }
}
