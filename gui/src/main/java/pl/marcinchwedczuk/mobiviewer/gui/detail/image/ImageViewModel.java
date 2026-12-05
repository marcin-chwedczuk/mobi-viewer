package pl.marcinchwedczuk.mobiviewer.gui.detail.image;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.scene.image.Image;
import pl.marcinchwedczuk.mobiviewer.gui.detail.DetailViewModel;
import pl.marcinchwedczuk.mobiviewer.domain.structure.ImageContent;

import java.io.ByteArrayInputStream;

public final class ImageViewModel implements DetailViewModel {
    private final Image image;
    private final String info;
    private final BooleanProperty fitToWindow = new SimpleBooleanProperty(this, "fitToWindow", true);

    public ImageViewModel(ImageContent content) {
        byte[] bytes = new byte[content.data().remaining()];
        content.data().get(0, bytes);
        this.image = new Image(new ByteArrayInputStream(bytes));

        this.info = image.isError()
                ? "%s · %,d bytes · cannot decode image".formatted(content.format(), bytes.length)
                : "%s · %d × %d px · %,d bytes".formatted(
                        content.format(), (int) image.getWidth(), (int) image.getHeight(), bytes.length);
    }

    public Image image() {
        return image;
    }

    public String info() {
        return info;
    }

    public BooleanProperty fitToWindowProperty() {
        return fitToWindow;
    }
}
