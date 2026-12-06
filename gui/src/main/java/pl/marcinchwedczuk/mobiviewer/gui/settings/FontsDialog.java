package pl.marcinchwedczuk.mobiviewer.gui.settings;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.GridPane;
import javafx.scene.text.Font;
import javafx.scene.text.Text;
import javafx.stage.Window;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** View › Fonts…: family and size of the regular and the monospace font, with a preview of each. */
public final class FontsDialog extends Dialog<FontSettings> {
    private static final String SAMPLE = "AaBbCc 0123 <p class=\"x\">";
    private static final List<String> LOGICAL = List.of("System", "SansSerif", "Serif", "Monospaced");

    private static List<String> monospacedFamilies;

    private final ComboBox<String> regularFamily = new ComboBox<>();
    private final Spinner<Integer> regularSize = sizeSpinner();
    private final ComboBox<String> monoFamily = new ComboBox<>();
    private final Spinner<Integer> monoSize = sizeSpinner();
    private final CheckBox onlyMonospaced = new CheckBox("Only monospaced fonts");
    private final Label regularPreview = new Label(SAMPLE);
    private final Label monoPreview = new Label(SAMPLE);

    public FontsDialog(Window owner, FontSettings current) {
        initOwner(owner);
        setTitle("Fonts");
        setHeaderText(null);
        getDialogPane().setId("fonts-dialog");

        List<String> all = new ArrayList<>(LOGICAL);
        all.addAll(Font.getFamilies());
        regularFamily.setItems(FXCollections.observableArrayList(all));
        onlyMonospaced.setSelected(true);
        onlyMonospaced.selectedProperty().subscribe(only -> {
            String selected = monoFamily.getValue();
            monoFamily.setItems(only ? monospaced(all) : FXCollections.observableArrayList(all));
            monoFamily.setValue(selected);
        });
        for (ComboBox<String> box : List.of(regularFamily, monoFamily)) {
            box.setEditable(false);
            box.setVisibleRowCount(16);
            box.setPrefWidth(260);
        }
        show(current);

        GridPane grid = new GridPane();
        grid.setHgap(8);
        grid.setVgap(8);
        grid.setPadding(new Insets(12));
        grid.addRow(0, new Label("Regular"), regularFamily, regularSize);
        grid.add(hint("Tree, tables, header values and help."), 1, 1, 2, 1);
        grid.add(regularPreview, 1, 2, 2, 1);
        grid.addRow(3, new Label("Monospace"), monoFamily, monoSize);
        grid.add(onlyMonospaced, 1, 4, 2, 1);
        grid.add(hint("HTML and CSS text, hex dumps, offsets and raw bytes."), 1, 5, 2, 1);
        grid.add(monoPreview, 1, 6, 2, 1);
        getDialogPane().setContent(grid);

        ButtonType reset = new ButtonType("Defaults", ButtonBar.ButtonData.LEFT);
        getDialogPane().getButtonTypes().addAll(reset, ButtonType.OK, ButtonType.CANCEL);
        Button resetButton = (Button) getDialogPane().lookupButton(reset);
        resetButton.addEventFilter(javafx.event.ActionEvent.ACTION, e -> {
            show(FontSettings.DEFAULTS);
            e.consume(); // keep the dialog open
        });

        regularFamily.valueProperty().subscribe(v -> updatePreviews());
        regularSize.valueProperty().subscribe(v -> updatePreviews());
        monoFamily.valueProperty().subscribe(v -> updatePreviews());
        monoSize.valueProperty().subscribe(v -> updatePreviews());

        setResultConverter(button -> button == ButtonType.OK ? settings() : null);
    }

    public static Optional<FontSettings> ask(Window owner, FontSettings current) {
        return new FontsDialog(owner, current).showAndWait();
    }

    private void show(FontSettings s) {
        regularFamily.setValue(s.regularFamily());
        regularSize.getValueFactory().setValue(s.regularSize());
        if (onlyMonospaced.isSelected() && !monoFamily.getItems().contains(s.monoFamily())) onlyMonospaced.setSelected(false);
        monoFamily.setValue(s.monoFamily());
        monoSize.getValueFactory().setValue(s.monoSize());
    }

    FontSettings settings() {
        return new FontSettings(regularFamily.getValue(), regularSize.getValue(), monoFamily.getValue(), monoSize.getValue());
    }

    private void updatePreviews() {
        FontSettings s = settings();
        regularPreview.setFont(Font.font(s.regularFamily(), s.regularSize()));
        monoPreview.setFont(Font.font(s.monoFamily(), s.monoSize()));
    }

    private static Spinner<Integer> sizeSpinner() {
        Spinner<Integer> spinner = new Spinner<>(FontSettings.MIN_SIZE, FontSettings.MAX_SIZE, 12);
        spinner.setPrefWidth(80);
        return spinner;
    }

    private static Label hint(String text) {
        Label label = new Label(text);
        label.getStyleClass().add("info-label");
        return label;
    }

    /** Families whose narrow and wide letters have the same width (measured once). */
    private static ObservableList<String> monospaced(List<String> families) {
        if (monospacedFamilies == null) {
            List<String> found = new ArrayList<>();
            for (String family : families) {
                if (family.equals("Monospaced") || isMonospaced(family)) found.add(family);
            }
            monospacedFamilies = found;
        }
        return FXCollections.observableArrayList(monospacedFamilies);
    }

    private static boolean isMonospaced(String family) {
        Font font = Font.font(family, 20);
        return Math.abs(width("iiiiiiii", font) - width("WWWWWWWW", font)) < 0.5
                && Math.abs(width("........", font) - width("mmmmmmmm", font)) < 0.5;
    }

    private static double width(String text, Font font) {
        Text t = new Text(text);
        t.setFont(font);
        return t.getLayoutBounds().getWidth();
    }
}
