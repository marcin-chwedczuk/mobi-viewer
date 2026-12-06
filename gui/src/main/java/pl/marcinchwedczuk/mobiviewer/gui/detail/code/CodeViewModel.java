package pl.marcinchwedczuk.mobiviewer.gui.detail.code;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.beans.property.SimpleBooleanProperty;
import pl.marcinchwedczuk.mobiviewer.domain.structure.TextContent;
import pl.marcinchwedczuk.mobiviewer.domain.structure.TextLanguage;
import pl.marcinchwedczuk.mobiviewer.gui.detail.DetailViewModel;

import java.util.List;

/**
 * Text resource displayed as source code. HTML is never rendered, for security reasons.
 * The displayed text may have line breaks added (see {@link DisplayText}); the original is never changed.
 */
public final class CodeViewModel implements DetailViewModel {
    /** Texts with lines longer than this are wrapped by default. */
    static final int LONG_LINE = 1000;

    private final String text;
    private final TextLanguage language;
    private final String originalInfo;

    private final BooleanProperty wrapText = new SimpleBooleanProperty(this, "wrapText", false);
    private final BooleanProperty formatHtml = new SimpleBooleanProperty(this, "formatHtml", true);
    private final ReadOnlyStringWrapper displayText = new ReadOnlyStringWrapper(this, "displayText");
    private final ReadOnlyStringWrapper info = new ReadOnlyStringWrapper(this, "info");

    public CodeViewModel(TextContent content) {
        this.text = content.text();
        this.language = content.language();
        long lines = text.isEmpty() ? 0 : text.lines().count();
        this.originalInfo = "%s · %,d %s · %,d characters".formatted(
                language, lines, lines == 1 ? "line" : "lines", text.length());

        formatHtml.addListener((obs, was, now) -> updateDisplayText());
        updateDisplayText();
        wrapText.set(displayText.get().lines().anyMatch(line -> line.length() > LONG_LINE));
    }

    private void updateDisplayText() {
        String shown = canFormat() && formatHtml.get() ? DisplayText.formatHtml(text) : text;
        shown = DisplayText.splitLongLines(shown, DisplayText.MAX_LINE);
        displayText.set(shown);
        info.set(shown.equals(text) ? originalInfo : "%s · shown as %,d lines".formatted(originalInfo, shown.lines().count()));
    }

    /** Whether "Format HTML" applies to this text. */
    public boolean canFormat() {
        return language == TextLanguage.HTML || language == TextLanguage.XML;
    }

    /** The original text, as stored in the file. */
    public String text() {
        return text;
    }

    public TextLanguage language() {
        return language;
    }

    /** Styled spans of one displayed line. */
    List<Highlighter.Span> highlight(String line) {
        return Highlighter.spans(line, language);
    }

    public ReadOnlyStringProperty displayTextProperty() { return displayText.getReadOnlyProperty(); }
    public ReadOnlyStringProperty infoProperty() { return info.getReadOnlyProperty(); }
    public BooleanProperty wrapTextProperty() { return wrapText; }
    public BooleanProperty formatHtmlProperty() { return formatHtml; }
}
