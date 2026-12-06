package pl.marcinchwedczuk.mobiviewer.domain.structure;

import java.util.regex.Pattern;

/** Names of files saved from a book. They are made by the parser, never taken from the book. */
public final class FileNames {
    private static final Pattern SAFE = Pattern.compile("[A-Za-z0-9_-][A-Za-z0-9._-]{0,99}");

    private FileNames() { }

    /** Only letters, digits, {@code .}, {@code _} and {@code -}; no path separators, not starting with a dot. */
    public static boolean isSafe(String name) {
        return SAFE.matcher(name).matches() && !name.contains("..");
    }

    /**
     * A safe name made from any text, e.g. the name of the opened book: characters other than letters,
     * digits, {@code .}, {@code _} and {@code -} become {@code _}.
     */
    public static String sanitize(String text) {
        String name = text.replaceAll("[^A-Za-z0-9._-]+", "_").replaceAll("\\.{2,}", ".").replaceAll("^[._]+", "");
        if (name.length() > 80) name = name.substring(0, 80);
        return name.isEmpty() ? "book" : name;
    }
}
