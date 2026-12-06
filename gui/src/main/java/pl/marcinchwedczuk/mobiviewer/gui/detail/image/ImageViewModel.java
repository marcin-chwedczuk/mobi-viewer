package pl.marcinchwedczuk.mobiviewer.gui.detail.image;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.scene.image.Image;
import pl.marcinchwedczuk.mobiviewer.domain.structure.ImageCheck;
import pl.marcinchwedczuk.mobiviewer.domain.structure.ImageContent;
import pl.marcinchwedczuk.mobiviewer.gui.detail.DetailViewModel;

import java.io.ByteArrayInputStream;
import java.util.Optional;

/**
 * An image from the (untrusted) file. Its size is read from the header first: images that would take
 * too much memory when decoded are not decoded at all (see {@link ImageCheck}).
 */
public final class ImageViewModel implements DetailViewModel {
    private final Image image;
    private final String info;
    private final Optional<String> problem;
    private final BooleanProperty fitToWindow = new SimpleBooleanProperty(this, "fitToWindow", true);

    public ImageViewModel(ImageContent content) {
        int size = content.data().remaining();
        ImageCheck.Result check = ImageCheck.check(content);
        if (!check.safe()) {
            image = null;
            problem = check.problem().map(p -> p + " The bytes are shown in the hex view of the record.");
            info = "%s · %,d bytes · not decoded".formatted(content.format(), size);
            return;
        }

        Image decoded = decode(content);
        if (decoded == null || decoded.isError()) {
            image = null;
            problem = Optional.of("The image cannot be decoded.");
            info = "%s · %,d bytes · cannot decode image".formatted(content.format(), size);
        } else {
            image = decoded;
            problem = Optional.empty();
            ImageCheck.Header header = check.header().orElseThrow();
            info = "%s · %d × %d px%s · %,d bytes".formatted(content.format(), (int) decoded.getWidth(),
                    (int) decoded.getHeight(), header.frames() > 1 ? " · %d frames".formatted(header.frames()) : "", size);
        }
    }

    private static Image decode(ImageContent content) {
        byte[] bytes = new byte[content.data().remaining()];
        content.data().get(0, bytes);
        try {
            return new Image(new ByteArrayInputStream(bytes));
        } catch (RuntimeException e) {
            return null; // a decoder bug on malformed data must not break the view
        }
    }

    /** The decoded image, or null when it is not shown (see {@link #problem()}). */
    public Image image() {
        return image;
    }

    public String info() {
        return info;
    }

    /** Why the image is not shown. */
    public Optional<String> problem() {
        return problem;
    }

    public BooleanProperty fitToWindowProperty() {
        return fitToWindow;
    }
}
