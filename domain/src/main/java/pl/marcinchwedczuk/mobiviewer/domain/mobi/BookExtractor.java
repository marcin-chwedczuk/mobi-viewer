package pl.marcinchwedczuk.mobiviewer.domain.mobi;

import pl.marcinchwedczuk.mobiviewer.domain.structure.EmptyContent;
import pl.marcinchwedczuk.mobiviewer.domain.structure.FileNames;
import pl.marcinchwedczuk.mobiviewer.domain.structure.NodeFiles;
import pl.marcinchwedczuk.mobiviewer.domain.structure.StructureNode;

import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Writes the files of a book (images, fonts, HTML and CSS, see {@link StructureNode#fileName()}) to a new
 * folder: {@code images/}, {@code fonts/}, {@code styles/} and {@code text/}. When the book has a MOBI 6/7
 * and a KF8 part with text, text and styles go to a subfolder per part ({@code text/kf8/}).
 * Never overwrites: the folder is new, and file names are made by the parser.
 */
public final class BookExtractor {
    /** One file to write, relative to the extraction folder. */
    public record Item(String folder, String name, StructureNode node) {
        public String path() { return folder + "/" + name; }
    }

    /** @param notes e.g. parts whose text could not be extracted */
    public record Plan(List<Item> items, List<String> notes) { }

    public record Result(Path folder, int files, long bytes, List<String> notes) { }

    @FunctionalInterface
    public interface Progress {
        void update(int done, int total);
    }

    private BookExtractor() { }

    /** What would be written for the tree of a loaded book. */
    public static Plan plan(StructureNode root) {
        List<StructureNode> sections = root.children().stream().filter(BookExtractor::isSection).toList();
        long sectionsWithText = sections.stream().filter(s -> hasText(s)).count();

        List<Item> items = new ArrayList<>();
        List<String> notes = new ArrayList<>();
        Set<String> paths = new HashSet<>();
        for (StructureNode child : root.children()) {
            String subfolder = isSection(child) && sectionsWithText > 1
                    ? child.title().toLowerCase(Locale.ROOT).replace(' ', '-') : "";
            collect(child, child.title(), subfolder, items, notes, paths);
        }
        return new Plan(List.copyOf(items), List.copyOf(notes));
    }

    /**
     * Writes the planned files to a new folder in {@code parent}, named after the book file
     * ({@code book}, then {@code book-2}, … when it exists).
     */
    public static Result extract(StructureNode root, String bookFileName, Path parent, Progress progress) throws IOException {
        Plan plan = plan(root);
        Path folder = newFolder(parent, folderName(bookFileName));
        long bytes = 0;
        int done = 0;
        for (Item item : plan.items()) {
            Path dir = folder.resolve(item.folder()).normalize();
            Path file = dir.resolve(item.name()).normalize();
            if (!file.startsWith(folder)) throw new IOException("Refusing to write outside of " + folder + ": " + file);
            Files.createDirectories(dir);
            byte[] data = NodeFiles.bytes(item.node().content()).orElseThrow();
            Files.write(file, data, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
            bytes += data.length;
            progress.update(++done, plan.items().size());
        }
        return new Result(folder, done, bytes, plan.notes());
    }

    /** {@code The Rehearsal.mobi} → {@code The_Rehearsal}. */
    static String folderName(String bookFileName) {
        int dot = bookFileName.lastIndexOf('.');
        return FileNames.sanitize(dot > 0 ? bookFileName.substring(0, dot) : bookFileName);
    }

    private static Path newFolder(Path parent, String name) throws IOException {
        for (int i = 1; i < 1000; i++) {
            Path folder = parent.resolve(i == 1 ? name : name + "-" + i);
            try {
                return Files.createDirectory(folder).toRealPath();
            } catch (FileAlreadyExistsException e) {
                // try the next name
            }
        }
        throw new IOException("Cannot create a new folder for " + name + " in " + parent);
    }

    private static boolean isSection(StructureNode node) {
        return node.title().equals("KF8") || node.title().startsWith("MOBI ");
    }

    private static boolean hasText(StructureNode node) {
        if (node.fileName().isPresent() && NodeFiles.folder(node.content()).matches("text|styles")) return true;
        return node.children().stream().anyMatch(BookExtractor::hasText);
    }

    private static void collect(StructureNode node, String section, String subfolder, List<Item> items,
                                List<String> notes, Set<String> paths) {
        if (node.title().equals("Book Text") && node.content() instanceof EmptyContent empty) {
            notes.add("%s: the text is not extracted. %s".formatted(section, empty.message()));
        }
        if (node.fileName().isPresent() && NodeFiles.hasBytes(node.content())) {
            String folder = NodeFiles.folder(node.content());
            if (!subfolder.isEmpty() && (folder.equals("text") || folder.equals("styles"))) folder += "/" + subfolder;
            Item item = new Item(folder, node.fileName().get(), node);
            if (paths.add(item.path())) items.add(item);
        }
        for (StructureNode child : node.children()) collect(child, section, subfolder, items, notes, paths);
    }
}
