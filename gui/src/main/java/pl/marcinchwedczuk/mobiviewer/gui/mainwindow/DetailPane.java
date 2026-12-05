package pl.marcinchwedczuk.mobiviewer.gui.mainwindow;

import javafx.scene.layout.StackPane;
import pl.marcinchwedczuk.mobiviewer.gui.detail.DetailView;
import pl.marcinchwedczuk.mobiviewer.gui.detail.DetailViewModel;
import pl.marcinchwedczuk.mobiviewer.gui.detail.code.CodeView;
import pl.marcinchwedczuk.mobiviewer.gui.detail.code.CodeViewModel;
import pl.marcinchwedczuk.mobiviewer.gui.detail.empty.EmptyView;
import pl.marcinchwedczuk.mobiviewer.gui.detail.empty.EmptyViewModel;
import pl.marcinchwedczuk.mobiviewer.gui.detail.header.HeaderView;
import pl.marcinchwedczuk.mobiviewer.gui.detail.header.HeaderViewModel;
import pl.marcinchwedczuk.mobiviewer.gui.detail.hex.HexView;
import pl.marcinchwedczuk.mobiviewer.gui.detail.hex.HexViewModel;
import pl.marcinchwedczuk.mobiviewer.gui.detail.image.ImageView;
import pl.marcinchwedczuk.mobiviewer.gui.detail.image.ImageViewModel;
import pl.marcinchwedczuk.mobiviewer.gui.detail.table.TableDataView;
import pl.marcinchwedczuk.mobiviewer.gui.detail.table.TableDataViewModel;

import java.util.function.Supplier;

/**
 * Shows the view matching the current {@link DetailViewModel}.
 * Views are created lazily and reused, so e.g. split pane positions survive switching nodes.
 */
final class DetailPane {
    private final StackPane container;

    private final Lazy<EmptyView> emptyView = new Lazy<>(() -> DetailView.load(EmptyView.class));
    private final Lazy<HeaderView> headerView = new Lazy<>(() -> DetailView.load(HeaderView.class));
    private final Lazy<TableDataView> tableView = new Lazy<>(() -> DetailView.load(TableDataView.class));
    private final Lazy<ImageView> imageView = new Lazy<>(() -> DetailView.load(ImageView.class));
    private final Lazy<CodeView> codeView = new Lazy<>(() -> DetailView.load(CodeView.class));
    private final Lazy<HexView> hexView = new Lazy<>(() -> DetailView.load(HexView.class));

    DetailPane(StackPane container) {
        this.container = container;
    }

    void show(DetailViewModel viewModel) {
        switch (viewModel) {
            case EmptyViewModel vm -> show(emptyView.get(), vm);
            case HeaderViewModel vm -> show(headerView.get(), vm);
            case TableDataViewModel vm -> show(tableView.get(), vm);
            case ImageViewModel vm -> show(imageView.get(), vm);
            case CodeViewModel vm -> show(codeView.get(), vm);
            case HexViewModel vm -> show(hexView.get(), vm);
        }
    }

    private <VM extends DetailViewModel> void show(DetailView<VM> view, VM viewModel) {
        view.bind(viewModel);
        if (container.getChildren().size() != 1 || container.getChildren().getFirst() != view.root()) {
            container.getChildren().setAll(view.root());
        }
    }

    private static final class Lazy<T> {
        private final Supplier<T> factory;
        private T value;

        Lazy(Supplier<T> factory) { this.factory = factory; }

        T get() {
            if (value == null) value = factory.get();
            return value;
        }
    }
}
