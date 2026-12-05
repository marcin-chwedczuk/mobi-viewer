package pl.marcinchwedczuk.mobiviewer.gui.help;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parser for the small HTML subset used by help texts:
 * {@code <p> <br> <b>/<strong> <i>/<em> <code> <ul> <li>} and the entities
 * {@code &lt; &gt; &amp; &quot; &apos; &nbsp; &ndash; &mdash; &hellip; &#NN; &#xHH;}.
 * <p>
 * Anything else (unknown tags, attributes, scripts...) is kept as literal text, so the
 * output is always safe to display. Whitespace is collapsed as in HTML.
 * The result is a flat list of styled text runs; block structure is turned into newlines.
 */
public final class MiniHtml {
    public record Run(String text, boolean bold, boolean italic, boolean code) {
        public Run {
            Objects.requireNonNull(text, "text");
        }
    }

    private static final Pattern TAG = Pattern.compile("<(/?)([a-zA-Z]+)\\s*(/?)>");
    private static final Pattern ENTITY = Pattern.compile("&(#x[0-9a-fA-F]{1,6}|#[0-9]{1,7}|[a-zA-Z]+);");
    private static final Map<String, String> NAMED_ENTITIES = Map.of(
            "lt", "<", "gt", ">", "amp", "&", "quot", "\"", "apos", "'", "nbsp", String.valueOf((char) 0xA0),
            "ndash", "–", "mdash", "—", "hellip", "…");

    private MiniHtml() { }

    public static List<Run> parse(String html) {
        return new Parser(html).parse();
    }

    private static final class Parser {
        private final String html;
        private final List<Run> runs = new ArrayList<>();
        private final StringBuilder current = new StringBuilder();
        private int boldDepth, italicDepth, codeDepth;
        /** Last character emitted (in flushed runs or in {@code current}); 0 = nothing emitted yet. */
        private char last = 0;
        private char beforeLast = 0;

        Parser(String html) {
            this.html = Objects.requireNonNull(html, "html");
        }

        List<Run> parse() {
            int i = 0;
            while (i < html.length()) {
                char c = html.charAt(i);
                if (c == '<') {
                    Matcher m = TAG.matcher(html).region(i, html.length());
                    if (m.lookingAt() && handleTag(m.group(2).toLowerCase(), !m.group(1).isEmpty())) {
                        i = m.end();
                        continue;
                    }
                } else if (c == '&') {
                    Matcher m = ENTITY.matcher(html).region(i, html.length());
                    if (m.lookingAt()) {
                        String decoded = decodeEntity(m.group(1));
                        if (decoded != null) {
                            emitText(decoded);
                            i = m.end();
                            continue;
                        }
                    }
                }
                emitChar(c);
                i++;
            }
            flush();
            trimTrailingRuns();
            return List.copyOf(runs);
        }

        /** @return false when the tag is not supported (it is then rendered as text). */
        private boolean handleTag(String name, boolean closing) {
            switch (name) {
                case "b", "strong" -> { flush(); boldDepth = adjust(boldDepth, closing); }
                case "i", "em" -> { flush(); italicDepth = adjust(italicDepth, closing); }
                case "code" -> { flush(); codeDepth = adjust(codeDepth, closing); }
                case "p", "ul" -> paragraphBreak();
                case "br" -> lineBreak();
                case "li" -> {
                    if (!closing) {
                        if (last != 0 && last != '\n') lineBreak();
                        emitRaw("• ");
                    }
                }
                default -> { return false; }
            }
            return true;
        }

        private static int adjust(int depth, boolean closing) {
            return closing ? Math.max(0, depth - 1) : depth + 1;
        }

        private static String decodeEntity(String entity) {
            try {
                if (entity.startsWith("#x")) return Character.toString(Integer.parseInt(entity.substring(2), 16));
                if (entity.startsWith("#")) return Character.toString(Integer.parseInt(entity.substring(1)));
            } catch (IllegalArgumentException e) {
                return null; // not a valid code point
            }
            return NAMED_ENTITIES.get(entity);
        }

        private void emitText(String s) {
            s.chars().forEach(ch -> emitChar((char) ch));
        }

        private void emitChar(char c) {
            if (c == ' ' || c == '\t' || c == '\n' || c == '\r' || c == '\f') {
                // Collapse whitespace; no whitespace at the start of a line.
                if (last == 0 || last == ' ' || last == '\n') return;
                c = ' ';
            }
            emitRaw(String.valueOf(c));
        }

        private void emitRaw(String s) {
            for (int i = 0; i < s.length(); i++) {
                beforeLast = last;
                last = s.charAt(i);
            }
            current.append(s);
        }

        private void lineBreak() {
            trimTrailingWhitespace();
            emitRaw("\n");
        }

        private void paragraphBreak() {
            trimTrailingWhitespace();
            if (last == 0) return;                          // nothing emitted yet
            if (last != '\n') emitRaw("\n");
            if (beforeLast != '\n') emitRaw("\n");
        }

        private void trimTrailingWhitespace() {
            // Only a single collapsed space can trail, and only in the current run
            // (style changes flush, but a space emitted right before them stays in the old run).
            if (last != ' ') return;
            if (!current.isEmpty()) {
                current.setLength(current.length() - 1);
            } else {
                Run prev = runs.removeLast();
                String text = prev.text().substring(0, prev.text().length() - 1);
                if (!text.isEmpty()) runs.add(new Run(text, prev.bold(), prev.italic(), prev.code()));
            }
            last = beforeLast;
            beforeLast = 0; // unknown, but only ever compared against '\n' after a trim
        }

        /** Removes trailing spaces and newlines (e.g. from a closing {@code </p>}) at the very end. */
        private void trimTrailingRuns() {
            while (!runs.isEmpty()) {
                Run lastRun = runs.removeLast();
                String text = lastRun.text().stripTrailing();
                if (!text.isEmpty()) {
                    runs.add(new Run(text, lastRun.bold(), lastRun.italic(), lastRun.code()));
                    return;
                }
            }
        }

        private void flush() {
            if (current.isEmpty()) return;
            runs.add(new Run(current.toString(), boldDepth > 0, italicDepth > 0, codeDepth > 0));
            current.setLength(0);
        }
    }
}
