package pl.marcinchwedczuk.mobiviewer.gui.settings;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

/**
 * The two fonts of the application: the regular one (tree, tables, header values, help) and the
 * monospace one (HTML and CSS text, hex dumps, offsets and raw bytes).
 */
public record FontSettings(String regularFamily, int regularSize, String monoFamily, int monoSize) {
    public static final int MIN_SIZE = 8, MAX_SIZE = 36;
    private static final String DEFAULT_REGULAR = "System", DEFAULT_MONO = "Monospaced";
    public static final FontSettings DEFAULTS = new FontSettings(DEFAULT_REGULAR, 13, DEFAULT_MONO, 12);

    public FontSettings {
        regularFamily = cleanFamily(regularFamily, DEFAULT_REGULAR);
        monoFamily = cleanFamily(monoFamily, DEFAULT_MONO);
        regularSize = clamp(regularSize);
        monoSize = clamp(monoSize);
    }

    /** Family names go into a stylesheet: characters that could end the CSS string are dropped. */
    private static String cleanFamily(String family, String fallback) {
        String clean = family == null ? "" : family.replaceAll("[\"'\\\\;{}<>\\p{Cntrl}]", "").strip();
        return clean.isEmpty() ? fallback : clean;
    }

    private static int clamp(int size) {
        return Math.max(MIN_SIZE, Math.min(MAX_SIZE, size));
    }

    /** The stylesheet applying the fonts; added after the main one, so it wins over it. */
    public String css() {
        int lineHeight = (int) Math.ceil(monoSize * 1.6);
        return """
                .root { -fx-font-family: "%1$s"; -fx-font-size: %2$dpx; }
                .table-cell.mono, .text-area.mono, .label.mono, .list-view.mono, .code-area.mono .text {
                    -fx-font-family: "%3$s"; -fx-font-size: %4$dpx;
                }
                .list-view.hex-lines { -fx-fixed-cell-size: %5$dpx; }
                .help-pane .help-run { -fx-font-size: %2$dpx; }
                .help-pane .code { -fx-font-family: "%3$s"; }
                """.formatted(regularFamily, regularSize, monoFamily, monoSize, lineHeight);
    }

    /** {@link #css()} as a URL for a stylesheet list. */
    public String cssDataUrl() {
        return "data:text/css;base64," + Base64.getEncoder().encodeToString(css().getBytes(StandardCharsets.UTF_8));
    }
}
