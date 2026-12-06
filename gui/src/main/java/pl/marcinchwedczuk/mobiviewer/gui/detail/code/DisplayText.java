package pl.marcinchwedczuk.mobiviewer.gui.detail.code;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Prepares text for display. The text view lays out each line as a whole, so very long lines
 * (MOBI 6 HTML is often one line of megabytes) must be broken up before they are shown.
 */
final class DisplayText {
    /** Longest line shown; longer lines are split, preferably after {@code >} or a space. */
    static final int MAX_LINE = 10_000;

    /** Tags that end a block of text; a line break is added after each of them. */
    private static final Pattern BREAK_AFTER = Pattern.compile(
            "(?i)</p>|<br\\s*/?>|</div>|</h[1-6]>|<head>|</head>|<body\\b[^>]*>|</body>|</li>|</tr>|</table>"
                    + "|</blockquote>|</idx:entry>|<mbp:pagebreak\\s*/?>");

    private DisplayText() { }

    /** Adds a line break after block-ending tags that are not already followed by one. */
    static String formatHtml(String html) {
        Matcher m = BREAK_AFTER.matcher(html);
        StringBuilder out = null;
        int copied = 0;
        while (m.find()) {
            int end = m.end();
            if (end == html.length() || html.charAt(end) == '\n' || html.charAt(end) == '\r') continue;
            if (out == null) out = new StringBuilder(html.length() + html.length() / 32);
            out.append(html, copied, end).append('\n');
            copied = end;
        }
        if (out == null) return html;
        return out.append(html, copied, html.length()).toString();
    }

    /** Splits lines longer than {@code max} characters. Returns the same string when no line is too long. */
    static String splitLongLines(String text, int max) {
        StringBuilder out = null;
        int copied = 0;
        int lineStart = 0;
        while (lineStart < text.length()) {
            int newline = text.indexOf('\n', lineStart);
            int lineEnd = newline < 0 ? text.length() : newline;
            int start = lineStart;
            while (lineEnd - start > max) {
                int cut = breakPoint(text, start, start + max);
                if (out == null) out = new StringBuilder(text.length() + text.length() / max + 16);
                out.append(text, copied, cut).append('\n');
                copied = cut;
                start = cut;
            }
            lineStart = lineEnd + 1;
        }
        if (out == null) return text;
        return out.append(text, copied, text.length()).toString();
    }

    private static int breakPoint(String text, int start, int limit) {
        for (int i = limit - 1; i >= start + (limit - start) / 2; i--) {
            char c = text.charAt(i);
            if (c == '>' || c == ' ') return i + 1;
        }
        return Character.isHighSurrogate(text.charAt(limit - 1)) ? limit - 1 : limit;
    }
}
