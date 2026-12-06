package pl.marcinchwedczuk.mobiviewer.gui.mainwindow;

import javafx.beans.property.*;
import pl.marcinchwedczuk.mobiviewer.gui.detail.DetailViewModel;
import pl.marcinchwedczuk.mobiviewer.gui.detail.DetailViewModels;
import pl.marcinchwedczuk.mobiviewer.gui.detail.empty.EmptyViewModel;
import pl.marcinchwedczuk.mobiviewer.domain.mobi.BookExtractor;
import pl.marcinchwedczuk.mobiviewer.gui.settings.FontSettings;
import pl.marcinchwedczuk.mobiviewer.domain.structure.StructureLoader;
import pl.marcinchwedczuk.mobiviewer.domain.structure.NodeFiles;
import pl.marcinchwedczuk.mobiviewer.domain.structure.StructureNode;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;

public final class MainWindowViewModel {
    static final String APP_NAME = "MOBI Viewer";
    static final String NO_FILE_MESSAGE = "Open a MOBI file with File › Open… or drop it onto this window.";

    private final StructureLoader loader;
    private final Executor backgroundExecutor;
    private final Executor uiExecutor;
    private final ErrorReporter errorReporter;

    private final ReadOnlyObjectWrapper<StructureNode> root = new ReadOnlyObjectWrapper<>(this, "root");
    private final ObjectProperty<StructureNode> selectedNode = new SimpleObjectProperty<>(this, "selectedNode");
    private final ReadOnlyObjectWrapper<DetailViewModel> detail =
            new ReadOnlyObjectWrapper<>(this, "detail", new EmptyViewModel(NO_FILE_MESSAGE));
    private final ReadOnlyStringWrapper detailTitle = new ReadOnlyStringWrapper(this, "detailTitle", "");
    private final ReadOnlyStringWrapper windowTitle = new ReadOnlyStringWrapper(this, "windowTitle", APP_NAME);
    private final ReadOnlyStringWrapper status = new ReadOnlyStringWrapper(this, "status", "No file opened");
    private final ReadOnlyBooleanWrapper loading = new ReadOnlyBooleanWrapper(this, "loading", false);
    private final ReadOnlyBooleanWrapper canGoBack = new ReadOnlyBooleanWrapper(this, "canGoBack", false);
    private final ReadOnlyBooleanWrapper canExtract = new ReadOnlyBooleanWrapper(this, "canExtract", false);
    private final ObjectProperty<FontSettings> fontSettings =
            new SimpleObjectProperty<>(this, "fontSettings", FontSettings.DEFAULTS);

    /** The file whose tree is shown. */
    private Path openedFile;

    /** Nodes the user left by following links, most recent last. */
    private final Deque<StructureNode> history = new ArrayDeque<>();

    /** Incremented on every open, so that a slow, outdated load cannot overwrite a newer one. */
    private long loadGeneration = 0;
    private String lastLoadedStatus = "No file opened";

    /**
     * @param backgroundExecutor runs file parsing
     * @param uiExecutor         runs on the JavaFX application thread (e.g. {@code Platform::runLater})
     */
    public MainWindowViewModel(StructureLoader loader, Executor backgroundExecutor, Executor uiExecutor,
                               ErrorReporter errorReporter) {
        this.loader = Objects.requireNonNull(loader);
        this.backgroundExecutor = Objects.requireNonNull(backgroundExecutor);
        this.uiExecutor = Objects.requireNonNull(uiExecutor);
        this.errorReporter = Objects.requireNonNull(errorReporter);

        selectedNode.subscribe(node -> {
            detail.set(node == null
                    ? new EmptyViewModel(root.get() == null ? NO_FILE_MESSAGE : "Select an item on the left.")
                    : DetailViewModels.forContent(node.content(), this::goToRecord));
            detailTitle.set(node == null ? "" : node.title());
        });
    }

    /** Must be called on the UI thread. */
    public CompletableFuture<Void> openFile(Path file) {
        long generation = ++loadGeneration;
        loading.set(true);
        status.set("Loading " + file.getFileName() + "…");

        return CompletableFuture
                .supplyAsync(() -> load(file), backgroundExecutor)
                .handleAsync((loaded, error) -> {
                    if (generation != loadGeneration) return null; // a newer file is being opened
                    loading.set(false);
                    if (error != null) {
                        Throwable cause = unwrap(error);
                        status.set(lastLoadedStatus);
                        errorReporter.reportError("Cannot open " + file.getFileName() + ": " + cause.getMessage(), cause);
                    } else {
                        history.clear();
                        canGoBack.set(false);
                        root.set(loaded.root());
                        openedFile = file;
                        canExtract.set(true);
                        selectedNode.set(loaded.root());
                        windowTitle.set(file.getFileName() + " — " + APP_NAME);
                        status.set(loaded.status());
                        lastLoadedStatus = loaded.status();
                    }
                    return null;
                }, uiExecutor);
    }

    /** Selects the node showing the record, remembering the current node for {@link #goBack()}. */
    public void goToRecord(int record) {
        StructureNode tree = root.get();
        if (tree == null) return;
        tree.findRecord(record).ifPresentOrElse(node -> {
            StructureNode current = selectedNode.get();
            if (current != null && current != node) {
                history.addLast(current);
                canGoBack.set(true);
            }
            selectedNode.set(node);
        }, () -> status.set("Record %d does not exist in this file.".formatted(record)));
    }

    /** Returns to the node selected before the last followed link. */
    public void goBack() {
        if (history.isEmpty()) return;
        selectedNode.set(history.removeLast());
        canGoBack.set(!history.isEmpty());
    }

    /**
     * Saves the file shown by the node (see {@link StructureNode#fileName()}) in the background.
     * Must be called on the UI thread.
     */
    public CompletableFuture<Void> saveNode(StructureNode node, Path target) {
        if (!canSave(node)) return CompletableFuture.completedFuture(null);
        return CompletableFuture
                .supplyAsync(() -> {
                    try {
                        byte[] bytes = NodeFiles.bytes(node.content()).orElseThrow();
                        Files.write(target, bytes);
                        return bytes.length;
                    } catch (IOException e) {
                        throw new UncheckedIOException(e);
                    }
                }, backgroundExecutor)
                .handleAsync((length, error) -> {
                    if (error != null) {
                        Throwable cause = unwrap(error);
                        errorReporter.reportError("Cannot save " + target.getFileName() + ": " + cause.getMessage(), cause);
                    } else {
                        status.set("Saved %s (%,d bytes)".formatted(target.toAbsolutePath(), length));
                    }
                    return null;
                }, uiExecutor);
    }

    /** Whether the node is a file that {@link #saveNode} can save. */
    public static boolean canSave(StructureNode node) {
        return node != null && node.fileName().isPresent() && NodeFiles.hasBytes(node.content());
    }

    /**
     * Writes the images, fonts and text of the opened book to a new folder in {@code parent}, in the
     * background. Completes with the result, or empty when nothing was extracted (errors are reported).
     * Must be called on the UI thread.
     */
    public CompletableFuture<Optional<BookExtractor.Result>> extract(Path parent) {
        StructureNode tree = root.get();
        if (tree == null || !canExtract.get()) return CompletableFuture.completedFuture(Optional.empty());
        String bookName = openedFile.getFileName().toString();
        canExtract.set(false);
        loading.set(true);
        status.set("Extracting " + bookName + "…");
        return CompletableFuture
                .supplyAsync(() -> {
                    try {
                        return BookExtractor.extract(tree, bookName, parent, (done, total) -> uiExecutor.execute(() ->
                                status.set("Extracting %s… %,d of %,d files".formatted(bookName, done, total))));
                    } catch (IOException e) {
                        throw new UncheckedIOException(e);
                    }
                }, backgroundExecutor)
                .handleAsync((result, error) -> {
                    loading.set(false);
                    canExtract.set(root.get() == tree);
                    if (error != null) {
                        Throwable cause = unwrap(error);
                        status.set(lastLoadedStatus);
                        errorReporter.reportError("Cannot extract " + bookName + ": " + cause.getMessage(), cause);
                        return Optional.<BookExtractor.Result>empty();
                    }
                    status.set("Extracted %s (%,d bytes) to %s".formatted(files(result.files()), result.bytes(), result.folder()));
                    return Optional.of(result);
                }, uiExecutor);
    }

    /** E.g. {@code 1 file}, {@code 1,024 files}. */
    static String files(int count) {
        return "%,d %s".formatted(count, count == 1 ? "file" : "files");
    }

    private record Loaded(StructureNode root, String status) { }

    private Loaded load(Path file) {
        try {
            long size = Files.size(file);
            StructureNode tree = loader.load(file);
            return new Loaded(tree, "%s · %,d bytes".formatted(file.toAbsolutePath(), size));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Strips the wrappers added by {@link CompletableFuture} and {@link #load(Path)}. */
    private static Throwable unwrap(Throwable error) {
        while ((error instanceof CompletionException || error instanceof UncheckedIOException)
                && error.getCause() != null) {
            error = error.getCause();
        }
        return error;
    }

    public ReadOnlyObjectProperty<StructureNode> rootProperty() { return root.getReadOnlyProperty(); }
    public ObjectProperty<StructureNode> selectedNodeProperty() { return selectedNode; }
    public ReadOnlyObjectProperty<DetailViewModel> detailProperty() { return detail.getReadOnlyProperty(); }
    public ReadOnlyStringProperty detailTitleProperty() { return detailTitle.getReadOnlyProperty(); }
    public ReadOnlyStringProperty windowTitleProperty() { return windowTitle.getReadOnlyProperty(); }
    public ReadOnlyStringProperty statusProperty() { return status.getReadOnlyProperty(); }
    public ReadOnlyBooleanProperty loadingProperty() { return loading.getReadOnlyProperty(); }
    public ReadOnlyBooleanProperty canGoBackProperty() { return canGoBack.getReadOnlyProperty(); }
    public ReadOnlyBooleanProperty canExtractProperty() { return canExtract.getReadOnlyProperty(); }
    /** The fonts of the window; set from the saved settings at start, and by View › Fonts…. */
    public ObjectProperty<FontSettings> fontSettingsProperty() { return fontSettings; }
}
