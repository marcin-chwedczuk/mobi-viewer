package pl.marcinchwedczuk.mobiviewer.gui.mainwindow;

import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TreeCell;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.control.Label;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.input.DragEvent;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.StackPane;
import javafx.scene.control.Alert;
import javafx.stage.DirectoryChooser;
import pl.marcinchwedczuk.mobiviewer.gui.settings.FontSettings;
import pl.marcinchwedczuk.mobiviewer.gui.settings.FontsDialog;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import org.kordamp.ikonli.javafx.FontIcon;
import pl.marcinchwedczuk.mobiviewer.domain.structure.StructureNode;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;

/**
 * Main window view. Contains no logic beyond wiring controls to {@link MainWindowViewModel}.
 */
public class MainWindow {
    public static MainWindow showOn(Stage stage, MainWindowViewModel viewModel) {
        FXMLLoader loader = new FXMLLoader(MainWindow.class.getResource("MainWindow.fxml"));
        try {
            loader.load();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        MainWindow view = loader.getController();
        view.bind(viewModel, stage);

        stage.setScene(new Scene(view.root));
        stage.titleProperty().bind(viewModel.windowTitleProperty());
        stage.setMinWidth(640);
        stage.setMinHeight(400);
        stage.show();
        return view;
    }

    @FXML private BorderPane root;
    @FXML private SplitPane mainSplit;
    @FXML private TreeView<StructureNode> structureTree;
    @FXML private Label detailTitleLabel;
    @FXML private StackPane detailContainer;
    @FXML private ProgressIndicator loadingIndicator;
    @FXML private Label statusLabel;
    @FXML private MenuItem backMenuItem;
    @FXML private MenuItem saveMenuItem;
    @FXML private MenuItem extractMenuItem;

    private MainWindowViewModel viewModel;
    private Stage stage;
    private File lastDirectory;
    private File lastSaveDirectory;

    @FXML
    private void initialize() {
        SplitPane.setResizableWithParent(structureTree, false);
        structureTree.setCellFactory(tree -> new TreeCell<>() {
            private final MenuItem saveItem = new MenuItem("Save As…");
            private final ContextMenu menu = new ContextMenu(saveItem);
            {
                saveItem.setOnAction(e -> {
                    if (getItem() != null) saveAs(getItem());
                });
            }

            @Override
            protected void updateItem(StructureNode node, boolean empty) {
                super.updateItem(node, empty);
                if (empty || node == null) {
                    setText(null);
                    setGraphic(null);
                    setContextMenu(null);
                    return;
                }
                setContextMenu(MainWindowViewModel.canSave(node) ? menu : null);
                setText(node.title());
                FontIcon icon = new FontIcon(NodeIcons.iconFor(node, getTreeItem() != null && getTreeItem().getParent() == null));
                icon.getStyleClass().add(NodeIcons.isError(node) ? "tree-icon-error" : "tree-icon");
                setGraphic(icon);
            }
        });

        root.setOnDragOver(this::onDragOver);
        root.setOnDragDropped(this::onDragDropped);
    }

    private void bind(MainWindowViewModel viewModel, Stage stage) {
        this.viewModel = viewModel;
        this.stage = stage;

        DetailPane detailPane = new DetailPane(detailContainer);
        viewModel.detailProperty().subscribe(detailPane::show);
        detailTitleLabel.textProperty().bind(viewModel.detailTitleProperty());
        statusLabel.textProperty().bind(viewModel.statusProperty());
        loadingIndicator.visibleProperty().bind(viewModel.loadingProperty());
        loadingIndicator.managedProperty().bind(viewModel.loadingProperty());
        backMenuItem.disableProperty().bind(viewModel.canGoBackProperty().not());
        viewModel.fontSettingsProperty().subscribe(this::applyFonts);
        extractMenuItem.disableProperty().bind(viewModel.canExtractProperty().not());
        saveMenuItem.disableProperty().bind(javafx.beans.binding.Bindings.createBooleanBinding(
                () -> !MainWindowViewModel.canSave(viewModel.selectedNodeProperty().get()), viewModel.selectedNodeProperty()));

        viewModel.rootProperty().subscribe(node -> structureTree.setRoot(node == null ? null : toTreeItem(node)));

        // Selection: view -> view model, and view model -> view (e.g. root selected after load).
        structureTree.getSelectionModel().selectedItemProperty().subscribe(item ->
                viewModel.selectedNodeProperty().set(item == null ? null : item.getValue()));
        viewModel.selectedNodeProperty().subscribe(this::selectInTree);
    }

    private static TreeItem<StructureNode> toTreeItem(StructureNode node) {
        TreeItem<StructureNode> item = new TreeItem<>(node);
        item.getChildren().setAll(node.children().stream().map(MainWindow::toTreeItem).toList());
        return item;
    }

    private void selectInTree(StructureNode node) {
        TreeItem<StructureNode> selected = structureTree.getSelectionModel().getSelectedItem();
        if (selected != null && selected.getValue() == node) return;

        TreeItem<StructureNode> item = node == null ? null : findItem(structureTree.getRoot(), node);
        if (item == null) {
            structureTree.getSelectionModel().clearSelection();
            return;
        }
        for (TreeItem<StructureNode> p = item.getParent(); p != null; p = p.getParent()) p.setExpanded(true);
        item.setExpanded(true);
        structureTree.getSelectionModel().select(item);
        int row = structureTree.getRow(item);
        if (row >= 0) structureTree.scrollTo(Math.max(0, row - 3));
    }

    private static TreeItem<StructureNode> findItem(TreeItem<StructureNode> item, StructureNode node) {
        if (item == null) return null;
        if (item.getValue() == node) return item;
        for (TreeItem<StructureNode> child : item.getChildren()) {
            TreeItem<StructureNode> found = findItem(child, node);
            if (found != null) return found;
        }
        return null;
    }

    @FXML
    private void onOpen() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Open MOBI File");
        chooser.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter("Kindle books (*.mobi, *.azw, *.azw3, *.prc)",
                        "*.mobi", "*.azw", "*.azw3", "*.prc"),
                new FileChooser.ExtensionFilter("All files", "*.*"));
        if (lastDirectory != null && lastDirectory.isDirectory()) chooser.setInitialDirectory(lastDirectory);

        File file = chooser.showOpenDialog(stage);
        if (file != null) {
            lastDirectory = file.getParentFile();
            viewModel.openFile(file.toPath());
        }
    }

    @FXML
    private void onSaveAs() {
        StructureNode node = viewModel.selectedNodeProperty().get();
        if (MainWindowViewModel.canSave(node)) saveAs(node);
    }

    /** Asks where to save the file shown by the node; the suggested name is the one the parser made. */
    private void saveAs(StructureNode node) {
        String name = node.fileName().orElseThrow();
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Save " + node.title());
        chooser.setInitialFileName(name);
        int dot = name.lastIndexOf('.');
        if (dot > 0) {
            String extension = name.substring(dot + 1);
            chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(
                    extension.toUpperCase(java.util.Locale.ROOT) + " files (*." + extension + ")", "*." + extension));
        }
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("All files", "*.*"));
        if (lastSaveDirectory != null && lastSaveDirectory.isDirectory()) chooser.setInitialDirectory(lastSaveDirectory);

        File file = chooser.showSaveDialog(stage);
        if (file != null) {
            lastSaveDirectory = file.getParentFile();
            viewModel.saveNode(node, file.toPath());
        }
    }

    /** The font stylesheet comes after the main one, so that it wins over it. */
    private void applyFonts(FontSettings settings) {
        root.getStylesheets().removeIf(url -> url.startsWith("data:text/css"));
        root.getStylesheets().add(settings.cssDataUrl());
    }

    @FXML
    private void onFonts() {
        FontsDialog.ask(stage, viewModel.fontSettingsProperty().get()).ifPresent(viewModel.fontSettingsProperty()::set);
    }

    @FXML
    private void onExtract() {
        DirectoryChooser chooser = new DirectoryChooser();
        chooser.setTitle("Extract Images, Fonts and Text To");
        if (lastSaveDirectory != null && lastSaveDirectory.isDirectory()) chooser.setInitialDirectory(lastSaveDirectory);
        File dir = chooser.showDialog(stage);
        if (dir == null) return;
        lastSaveDirectory = dir;
        viewModel.extract(dir.toPath()).thenAccept(result -> result.ifPresent(r -> {
            StringBuilder text = new StringBuilder("Extracted %s (%,d bytes) to:\n%s"
                    .formatted(MainWindowViewModel.files(r.files()), r.bytes(), r.folder()));
            r.notes().forEach(n -> text.append("\n\n").append(n));
            Alert alert = new Alert(Alert.AlertType.INFORMATION, text.toString());
            alert.setTitle("Extract");
            alert.setHeaderText(null);
            alert.initOwner(stage);
            alert.getDialogPane().setId("extract-dialog");
            alert.show();
        }));
    }

    @FXML
    private void onBack() {
        viewModel.goBack();
    }

    @FXML
    private void onQuit() {
        Platform.exit();
    }

    private void onDragOver(DragEvent event) {
        if (event.getDragboard().hasFiles() && event.getDragboard().getFiles().size() == 1) {
            event.acceptTransferModes(TransferMode.COPY);
        }
        event.consume();
    }

    private void onDragDropped(DragEvent event) {
        List<File> files = event.getDragboard().getFiles();
        boolean accepted = files.size() == 1 && files.getFirst().isFile();
        if (accepted) viewModel.openFile(files.getFirst().toPath());
        event.setDropCompleted(accepted);
        event.consume();
    }
}
