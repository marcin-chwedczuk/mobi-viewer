package pl.marcinchwedczuk.mobiviewer.gui.mainwindow;

import javafx.scene.control.Alert;

public final class UiService {
    private UiService() { }

    public static void errorDialog(String message, Throwable cause) {
        Alert alert = new Alert(Alert.AlertType.ERROR, message);
        alert.setTitle("Error");
        alert.setHeaderText(null);
        // ID for tests
        alert.getDialogPane().setId("error-dialog");
        alert.showAndWait();
    }
}
