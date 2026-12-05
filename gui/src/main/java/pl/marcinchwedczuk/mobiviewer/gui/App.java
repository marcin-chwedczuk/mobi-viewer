package pl.marcinchwedczuk.mobiviewer.gui;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.stage.Stage;
import pl.marcinchwedczuk.mobiviewer.domain.mobi.MobiStructureLoader;
import pl.marcinchwedczuk.mobiviewer.gui.mainwindow.MainWindow;
import pl.marcinchwedczuk.mobiviewer.gui.mainwindow.MainWindowViewModel;
import pl.marcinchwedczuk.mobiviewer.gui.mainwindow.UiService;

import java.nio.file.Path;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * JavaFX App. Usage: {@code gui [file.mobi]}
 */
public class App extends Application {
    private ExecutorService backgroundExecutor;

    @Override
    public void start(Stage stage) {
        backgroundExecutor = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "file-loader");
            thread.setDaemon(true);
            return thread;
        });

        var viewModel = new MainWindowViewModel(
                new MobiStructureLoader(), backgroundExecutor, Platform::runLater, UiService::errorDialog);
        MainWindow.showOn(stage, viewModel);

        getParameters().getUnnamed().stream().findFirst()
                .ifPresent(file -> viewModel.openFile(Path.of(file)));
    }

    @Override
    public void stop() {
        if (backgroundExecutor != null) backgroundExecutor.shutdownNow();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
