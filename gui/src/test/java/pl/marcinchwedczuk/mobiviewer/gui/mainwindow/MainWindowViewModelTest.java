package pl.marcinchwedczuk.mobiviewer.gui.mainwindow;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import pl.marcinchwedczuk.mobiviewer.domain.structure.*;
import pl.marcinchwedczuk.mobiviewer.gui.detail.empty.EmptyViewModel;
import pl.marcinchwedczuk.mobiviewer.gui.detail.header.HeaderViewModel;
import pl.marcinchwedczuk.mobiviewer.gui.detail.hex.HexViewModel;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;

import static org.assertj.core.api.Assertions.assertThat;

class MainWindowViewModelTest {
    private static final Executor SAME_THREAD = Runnable::run;

    @TempDir Path tempDir;

    private final List<String> errors = new ArrayList<>();

    private static final StructureNode HEADER = StructureNode.leaf("Header", new HeaderContent(List.of(
            new Field("Name", 0, ByteBuffer.wrap(new byte[] { 'A' }), "\"A\"", "<p>help</p>"))));
    private static final StructureNode BYTES = StructureNode.leaf("Bytes", new BinaryContent(0, ByteBuffer.allocate(20)));
    private static final StructureNode ROOT = StructureNode.group("book.mobi", List.of(HEADER, BYTES));

    private MainWindowViewModel viewModel(StructureLoader loader, Executor background) {
        return new MainWindowViewModel(loader, background, SAME_THREAD, (message, cause) -> errors.add(message));
    }

    private Path file(String name) throws IOException {
        return Files.write(tempDir.resolve(name), new byte[1234]);
    }

    @Test
    void file_nodes_are_saved_with_their_bytes() throws IOException {
        var vm = viewModel(file -> ROOT, SAME_THREAD);
        StructureNode image = StructureNode.leaf("Image", new ImageContent(ByteBuffer.wrap(new byte[] { 7, 8, 9 }), ImageFormat.PNG))
                .withFileName("image00003.png");
        Path target = tempDir.resolve("saved.png");

        assertThat(MainWindowViewModel.canSave(image)).isTrue();
        assertThat(MainWindowViewModel.canSave(HEADER)).isFalse();
        assertThat(MainWindowViewModel.canSave(null)).isFalse();
        vm.saveNode(image, target).join();

        assertThat(Files.readAllBytes(target)).containsExactly(7, 8, 9);
        assertThat(vm.statusProperty().get()).startsWith("Saved ").endsWith("saved.png (3 bytes)");
        assertThat(errors).isEmpty();
    }

    @Test
    void save_errors_are_reported() {
        var vm = viewModel(file -> ROOT, SAME_THREAD);
        StructureNode text = StructureNode.leaf("part0000.html", new TextContent("<p>", TextLanguage.HTML))
                .withFileName("part0000.html");

        vm.saveNode(text, tempDir.resolve("no-such-dir").resolve("part.html")).join();

        assertThat(errors).singleElement().asString().startsWith("Cannot save part.html");
    }

    @Test
    void extracts_files_of_the_opened_book() throws IOException {
        StructureNode css = StructureNode.leaf("Flow 1 — CSS", new TextContent("p {}", TextLanguage.CSS)).withFileName("flow0001.css");
        StructureNode tree = StructureNode.group("book.azw3", List.of(StructureNode.group("KF8", List.of(css))));
        var vm = viewModel(file -> tree, SAME_THREAD);
        assertThat(vm.canExtractProperty().get()).isFalse();
        vm.openFile(file("my book.azw3")).join();
        assertThat(vm.canExtractProperty().get()).isTrue();
        Path out = Files.createDirectory(tempDir.resolve("out"));

        var result = vm.extract(out).join();

        assertThat(result).hasValueSatisfying(r -> assertThat(r.files()).isEqualTo(1));
        assertThat(Files.readString(out.resolve("my_book/styles/flow0001.css"))).isEqualTo("p {}");
        assertThat(vm.statusProperty().get()).startsWith("Extracted 1 file (4 bytes) to ");
        assertThat(vm.canExtractProperty().get()).isTrue();
        assertThat(vm.loadingProperty().get()).isFalse();
    }

    @Test
    void extract_errors_are_reported() throws IOException {
        var vm = viewModel(file -> ROOT, SAME_THREAD);
        vm.openFile(file("book.mobi")).join();

        assertThat(vm.extract(tempDir.resolve("missing")).join()).isEmpty();

        assertThat(errors).singleElement().asString().startsWith("Cannot extract book.mobi");
        assertThat(vm.statusProperty().get()).endsWith("book.mobi · 1,234 bytes");
    }

    @Test
    void initially_shows_open_file_hint() {
        var vm = viewModel(file -> ROOT, SAME_THREAD);

        assertThat(vm.rootProperty().get()).isNull();
        assertThat(vm.windowTitleProperty().get()).isEqualTo("MOBI Viewer");
        assertThat(vm.detailProperty().get())
                .isInstanceOfSatisfying(EmptyViewModel.class, e -> assertThat(e.message()).contains("Open"));
    }

    @Test
    void opening_file_loads_tree_and_selects_root() throws IOException {
        var vm = viewModel(file -> ROOT, SAME_THREAD);

        vm.openFile(file("book.mobi")).join();

        assertThat(vm.rootProperty().get()).isSameAs(ROOT);
        assertThat(vm.selectedNodeProperty().get()).isSameAs(ROOT);
        assertThat(vm.detailTitleProperty().get()).isEqualTo("book.mobi");
        assertThat(vm.windowTitleProperty().get()).isEqualTo("book.mobi — MOBI Viewer");
        assertThat(vm.statusProperty().get()).endsWith("book.mobi · 1,234 bytes");
        assertThat(vm.loadingProperty().get()).isFalse();
        assertThat(errors).isEmpty();
    }

    @Test
    void selecting_node_switches_detail_view_model() throws IOException {
        var vm = viewModel(file -> ROOT, SAME_THREAD);
        vm.openFile(file("book.mobi")).join();

        vm.selectedNodeProperty().set(HEADER);
        assertThat(vm.detailProperty().get()).isInstanceOf(HeaderViewModel.class);
        assertThat(vm.detailTitleProperty().get()).isEqualTo("Header");

        vm.selectedNodeProperty().set(BYTES);
        assertThat(vm.detailProperty().get()).isInstanceOf(HexViewModel.class);
    }

    @Test
    void shows_loading_state_while_parsing() throws IOException {
        List<Runnable> pending = new ArrayList<>();
        var vm = viewModel(file -> ROOT, pending::add);

        var result = vm.openFile(file("book.mobi"));

        assertThat(vm.loadingProperty().get()).isTrue();
        assertThat(vm.statusProperty().get()).isEqualTo("Loading book.mobi…");

        pending.forEach(Runnable::run);
        result.join();
        assertThat(vm.loadingProperty().get()).isFalse();
    }

    @Test
    void failure_is_reported_and_previous_file_stays_open() throws IOException {
        Path good = file("good.mobi");
        var vm = viewModel(file -> {
            if (file.equals(good)) return ROOT;
            throw new IOException("Not a MOBI file");
        }, SAME_THREAD);
        vm.openFile(good).join();
        String status = vm.statusProperty().get();

        vm.openFile(file("bad.mobi")).join();

        assertThat(errors).containsExactly("Cannot open bad.mobi: Not a MOBI file");
        assertThat(vm.rootProperty().get()).isSameAs(ROOT);
        assertThat(vm.statusProperty().get()).isEqualTo(status);
        assertThat(vm.loadingProperty().get()).isFalse();
    }

    @Test
    void outdated_load_result_is_ignored() throws IOException {
        StructureNode first = StructureNode.group("first", List.of());
        StructureNode second = StructureNode.group("second", List.of());
        Path firstFile = file("first.mobi");
        List<Runnable> pending = new ArrayList<>();
        var vm = viewModel(file -> file.equals(firstFile) ? first : second, pending::add);

        var firstResult = vm.openFile(firstFile);
        var secondResult = vm.openFile(file("second.mobi"));
        pending.reversed().forEach(Runnable::run); // second finishes first
        secondResult.join();
        firstResult.join();

        assertThat(vm.rootProperty().get()).isSameAs(second);
        assertThat(vm.loadingProperty().get()).isFalse();
    }

    @Test
    void links_go_to_record_nodes_and_back() throws IOException {
        StructureNode record3 = StructureNode.leaf("Record 3", new BinaryContent(0, ByteBuffer.allocate(4))).withRecord(3);
        StructureNode root = StructureNode.group("book.mobi", List.of(HEADER, StructureNode.group("Images", List.of(record3))));
        var vm = viewModel(file -> root, SAME_THREAD);
        vm.openFile(file("book.mobi")).join();
        vm.selectedNodeProperty().set(HEADER);

        assertThat(vm.canGoBackProperty().get()).isFalse();
        vm.goToRecord(3);
        assertThat(vm.selectedNodeProperty().get()).isSameAs(record3);
        assertThat(vm.canGoBackProperty().get()).isTrue();

        vm.goBack();
        assertThat(vm.selectedNodeProperty().get()).isSameAs(HEADER);
        assertThat(vm.canGoBackProperty().get()).isFalse();
    }

    @Test
    void link_to_missing_record_is_explained_in_status() throws IOException {
        var vm = viewModel(file -> ROOT, SAME_THREAD);
        vm.openFile(file("book.mobi")).join();
        vm.selectedNodeProperty().set(HEADER);

        vm.goToRecord(99);
        assertThat(vm.selectedNodeProperty().get()).isSameAs(HEADER);
        assertThat(vm.statusProperty().get()).isEqualTo("Record 99 does not exist in this file.");
    }

    @Test
    void header_links_use_the_navigator() throws IOException {
        StructureNode record3 = StructureNode.leaf("Record 3", new BinaryContent(0, ByteBuffer.allocate(4))).withRecord(3);
        StructureNode linked = StructureNode.leaf("Header", new HeaderContent(List.of(
                new Field("FDST Record", 0, ByteBuffer.wrap(new byte[4]), "3", "").withTargetRecord(3))));
        var vm = viewModel(file -> StructureNode.group("book.mobi", List.of(linked, record3)), SAME_THREAD);
        vm.openFile(file("book.mobi")).join();
        vm.selectedNodeProperty().set(linked);

        HeaderViewModel header = (HeaderViewModel) vm.detailProperty().get();
        header.follow(header.fields().getFirst());
        assertThat(vm.selectedNodeProperty().get()).isSameAs(record3);
    }
}
