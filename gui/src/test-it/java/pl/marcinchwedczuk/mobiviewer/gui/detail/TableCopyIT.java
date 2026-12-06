package pl.marcinchwedczuk.mobiviewer.gui.detail;

import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.scene.Scene;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.testfx.api.FxRobot;
import org.testfx.api.FxToolkit;
import org.testfx.util.WaitForAsyncUtils;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

public class TableCopyIT {
    private final FxRobot robot = new FxRobot();

    @AfterEach
    public void cleanup() throws Exception {
        FxToolkit.cleanupStages();
    }

    private static TableColumn<List<String>, String> column(String name, int index) {
        var column = new TableColumn<List<String>, String>(name);
        column.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().get(index)));
        return column;
    }

    /** Headless Monocle has no working system clipboard. */
    private final java.util.concurrent.atomic.AtomicReference<String> copied = new java.util.concurrent.atomic.AtomicReference<>();

    private String clipboard() {
        return copied.get();
    }

    private TableView<List<String>> table;

    /** The right click shows the table's context menu; choose an item of it. */
    private void choose(String item) {
        MenuItem menuItem = table.getContextMenu().getItems().stream()
                .filter(m -> m.getText().equals(item)).findFirst().orElseThrow();
        assertThat(menuItem.isDisable()).isFalse();
        robot.interact(() -> {
            menuItem.fire();
            table.getContextMenu().hide();
        });
    }

    /** A context menu request on the cell showing the text (headless Monocle sends none for a right click). */
    private void requestMenuOn(String text) {
        javafx.scene.Node cell = robot.lookup(".table-cell")
                .match(n -> text.equals(((javafx.scene.control.TableCell<?, ?>) n).getText())).queryAs(javafx.scene.Node.class);
        robot.interact(() -> javafx.event.Event.fireEvent(cell, new javafx.scene.input.ContextMenuEvent(
                javafx.scene.input.ContextMenuEvent.CONTEXT_MENU_REQUESTED, 5, 5, 5, 5, false,
                new javafx.scene.input.PickResult(cell, 5, 5))));
    }

    @Test
    public void copies_the_clicked_cell_or_its_row() throws Exception {
        Stage stage = FxToolkit.registerPrimaryStage();
        WaitForAsyncUtils.asyncFx(() -> {
            table = new TableView<>(FXCollections.observableArrayList(
                    List.of("0", "short"), List.of("1", "second")));
            var name = column("Name", 0);
            var value = column("Value", 1);
            table.getColumns().setAll(List.of(name, value));
            TableCopy.install(table, Map.of(value, row -> row.get(1) + " (full)"), copied::set);
            stage.setScene(new Scene(table, 400, 200));
            stage.show();
            return null;
        }).get();

        requestMenuOn("second");
        choose("Copy Cell Value");
        assertThat(clipboard()).isEqualTo("second (full)");

        requestMenuOn("0");
        choose("Copy Row");
        assertThat(clipboard()).isEqualTo("0\tshort (full)");
    }
}
