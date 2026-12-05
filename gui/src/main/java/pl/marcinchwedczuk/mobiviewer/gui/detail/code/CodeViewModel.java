package pl.marcinchwedczuk.mobiviewer.gui.detail.code;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import pl.marcinchwedczuk.mobiviewer.gui.detail.DetailViewModel;
import pl.marcinchwedczuk.mobiviewer.domain.structure.TextContent;

/**
 * Text resource displayed as source code. HTML is never rendered, for security reasons.
 */
public final class CodeViewModel implements DetailViewModel {
    private final String text;
    private final String info;
    private final BooleanProperty wrapText = new SimpleBooleanProperty(this, "wrapText", false);

    public CodeViewModel(TextContent content) {
        this.text = content.text();
        long lines = text.isEmpty() ? 0 : text.lines().count();
        this.info = "%s · %,d lines · %,d characters".formatted(content.language(), lines, text.length());
    }

    public String text() {
        return text;
    }

    public String info() {
        return info;
    }

    public BooleanProperty wrapTextProperty() {
        return wrapText;
    }
}
