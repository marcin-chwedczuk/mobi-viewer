package pl.marcinchwedczuk.mobiviewer.gui.help;

import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;

/** Renders mini HTML help (see {@link MiniHtml}) into a {@link TextFlow}. */
public final class HelpRenderer {
    private HelpRenderer() { }

    public static void render(String html, TextFlow target) {
        target.getChildren().setAll(MiniHtml.parse(html).stream().map(HelpRenderer::toText).toList());
    }

    private static Text toText(MiniHtml.Run run) {
        Text text = new Text(run.text());
        text.getStyleClass().add("help-run");
        if (run.bold()) text.getStyleClass().add("bold");
        if (run.italic()) text.getStyleClass().add("italic");
        if (run.code()) text.getStyleClass().add("code");
        return text;
    }
}
