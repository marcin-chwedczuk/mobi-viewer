package pl.marcinchwedczuk.mobiviewer.gui.detail.code;

import javafx.application.Platform;
import javafx.beans.value.ChangeListener;
import javafx.fxml.FXML;
import javafx.scene.Parent;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.layout.BorderPane;
import org.fxmisc.flowless.VirtualizedScrollPane;
import org.fxmisc.richtext.CodeArea;
import org.fxmisc.richtext.model.StyleSpansBuilder;
import org.fxmisc.richtext.util.UndoUtils;
import pl.marcinchwedczuk.mobiviewer.gui.detail.DetailView;

import java.util.BitSet;
import java.util.Collection;
import java.util.List;

/**
 * Read-only source view. The text area is virtualized per line, so only the lines on screen are laid out
 * and highlighted; this keeps texts of tens of megabytes usable.
 */
public class CodeView implements DetailView<CodeViewModel> {
    /** Lines highlighted above and below the visible ones, so short scrolls show colors at once. */
    private static final int HIGHLIGHT_MARGIN = 30;

    @FXML private BorderPane root;
    @FXML private CheckBox wrapCheckBox;
    @FXML private CheckBox formatCheckBox;
    @FXML private Label infoLabel;

    /** Replaced by a new area on the same document when wrapping changes, see {@link #setWrap}. */
    private CodeArea area;
    private final BitSet highlighted = new BitSet();
    private final ChangeListener<String> textListener = (obs, old, text) -> show(text);
    private final Runnable afterLayout = this::highlightVisible;
    /** Number of lines of the shown text, i.e. paragraphs of the area. */
    private int lineCount;

    private CodeViewModel viewModel;

    @FXML
    private void initialize() {
        area = createArea(new CodeArea());
        wrapCheckBox.selectedProperty().addListener((obs, was, wrap) -> setWrap(wrap));
    }

    private CodeArea createArea(CodeArea newArea) {
        newArea.setEditable(false);
        newArea.setUndoManager(UndoUtils.noOpUndoManager());
        newArea.getStyleClass().add("mono");
        newArea.setWrapText(wrapCheckBox.isSelected());
        // Scrolling and resizing end with a layout pass; highlight whatever became visible.
        newArea.sceneProperty().addListener((obs, oldScene, newScene) -> {
            if (oldScene != null) oldScene.removePostLayoutPulseListener(afterLayout);
            if (newScene != null) newScene.addPostLayoutPulseListener(afterLayout);
        });
        root.setCenter(new VirtualizedScrollPane<>(newArea));
        return newArea;
    }

    /**
     * Changes wrapping by showing the same document in a new area. Turning wrapping off and on again in
     * the same area leaves lines wrapped at their unwrapped width: RichTextFX sets each line's minimum
     * width to its text width (ParagraphBox.layoutChildren) and Flowless keeps the widths of lines it
     * has measured, even ones no longer shown. A new area starts without them; the text, styles and
     * position are kept, as the document is shared and nothing is copied.
     */
    private void setWrap(boolean wrap) {
        if (area.isWrapText() == wrap) return;
        int top = firstVisibleLine();
        CodeArea old = area;
        area = createArea(new CodeArea(old.getContent()));
        old.dispose();
        area.showParagraphAtTop(top);
        Platform.runLater(() -> area.showParagraphAtTop(top));
    }

    private int firstVisibleLine() {
        try {
            return area.firstVisibleParToAllParIndex();
        } catch (RuntimeException noVisibleLines) {
            return 0;
        }
    }

    @Override
    public Parent root() { return root; }

    @Override
    public void bind(CodeViewModel newViewModel) {
        if (viewModel != null) {
            wrapCheckBox.selectedProperty().unbindBidirectional(viewModel.wrapTextProperty());
            formatCheckBox.selectedProperty().unbindBidirectional(viewModel.formatHtmlProperty());
            viewModel.displayTextProperty().removeListener(textListener);
            infoLabel.textProperty().unbind();
        }
        viewModel = newViewModel;

        wrapCheckBox.selectedProperty().bindBidirectional(newViewModel.wrapTextProperty());
        formatCheckBox.selectedProperty().bindBidirectional(newViewModel.formatHtmlProperty());
        formatCheckBox.setVisible(newViewModel.canFormat());
        formatCheckBox.setManaged(newViewModel.canFormat());
        infoLabel.textProperty().bind(newViewModel.infoProperty());
        newViewModel.displayTextProperty().addListener(textListener);
        show(newViewModel.displayTextProperty().get());
    }

    private void show(String text) {
        highlighted.clear();
        lineCount = (int) text.chars().filter(c -> c == '\n').count() + 1;
        area.replaceText(text);
        area.moveTo(0);
        area.showParagraphAtTop(0);
        // Line heights are estimated until the first layout, which can leave the view a few lines down.
        Platform.runLater(() -> area.showParagraphAtTop(0));
    }

    /** Highlights visible lines (and a margin around them) that are not highlighted yet. */
    private void highlightVisible() {
        if (viewModel == null) return;
        int first;
        int last;
        try {
            first = Math.max(0, area.firstVisibleParToAllParIndex() - HIGHLIGHT_MARGIN);
            last = Math.min(lineCount - 1, area.lastVisibleParToAllParIndex() + HIGHLIGHT_MARGIN);
        } catch (RuntimeException noVisibleLines) {
            return;
        }
        if (highlighted.nextClearBit(first) > last) return;
        for (int p = highlighted.nextClearBit(first); p <= last; p = highlighted.nextClearBit(p + 1)) {
            highlighted.set(p);
            List<Highlighter.Span> spans = viewModel.highlight(area.getParagraph(p).getText());
            if (spans.isEmpty() || (spans.size() == 1 && spans.getFirst().style().isEmpty())) continue;
            var builder = new StyleSpansBuilder<Collection<String>>();
            for (Highlighter.Span span : spans) {
                builder.add(span.style().isEmpty() ? List.of() : List.of(span.style()), span.length());
            }
            area.setStyleSpans(p, 0, builder.create());
        }
    }
}
