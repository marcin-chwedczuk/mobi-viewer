package pl.marcinchwedczuk.mobiviewer.gui.detail.code;

import pl.marcinchwedczuk.mobiviewer.domain.structure.TextLanguage;

import java.util.ArrayList;
import java.util.List;

/**
 * Splits one line of source into styled spans. Lines are highlighted on their own (only the visible
 * ones are), so constructs spanning lines, like multi-line comments, are only marked on their first line.
 */
final class Highlighter {
    static final String PLAIN = "";
    static final String TAG = "tag";
    static final String ATTRIBUTE = "attribute";
    static final String VALUE = "value";
    static final String COMMENT = "comment";
    static final String ENTITY = "entity";
    static final String PROPERTY = "property";
    static final String AT_RULE = "at-rule";

    /** A run of {@code length} characters in one style ({@link #PLAIN} for none). */
    record Span(String style, int length) { }

    private Highlighter() { }

    /** Spans covering the whole line, in order. Adjacent spans never share a style. */
    static List<Span> spans(String line, TextLanguage language) {
        var spans = new Spans();
        switch (language) {
            case HTML, XML -> markup(line, spans);
            case CSS -> css(line, spans);
            case PLAIN -> spans.add(PLAIN, line.length());
        }
        return spans.list;
    }

    private static void markup(String s, Spans out) {
        int i = 0;
        int n = s.length();
        while (i < n) {
            char c = s.charAt(i);
            if (s.startsWith("<!--", i)) {
                int end = s.indexOf("-->", i + 4);
                int stop = end < 0 ? n : end + 3;
                out.add(COMMENT, stop - i);
                i = stop;
            } else if (c == '<' && i + 1 < n && (Character.isLetter(s.charAt(i + 1)) || "/!?".indexOf(s.charAt(i + 1)) >= 0)) {
                i = tag(s, i, out);
            } else if (c == '&') {
                int end = entityEnd(s, i);
                if (end > i) {
                    out.add(ENTITY, end - i);
                    i = end;
                } else {
                    out.add(PLAIN, 1);
                    i++;
                }
            } else {
                int next = i + 1;
                while (next < n && s.charAt(next) != '<' && s.charAt(next) != '&') next++;
                out.add(PLAIN, next - i);
                i = next;
            }
        }
    }

    /** Highlights a tag starting at {@code <}; returns the index after it (or the end of line). */
    private static int tag(String s, int i, Spans out) {
        int n = s.length();
        int nameEnd = i + 1;
        if (nameEnd < n && "/!?".indexOf(s.charAt(nameEnd)) >= 0) nameEnd++;
        while (nameEnd < n && isNameChar(s.charAt(nameEnd))) nameEnd++;
        out.add(TAG, nameEnd - i);
        i = nameEnd;
        while (i < n) {
            char c = s.charAt(i);
            if (c == '>') {
                out.add(TAG, 1);
                return i + 1;
            } else if (c == '/' && i + 1 < n && s.charAt(i + 1) == '>') {
                out.add(TAG, 2);
                return i + 2;
            } else if (c == '"' || c == '\'') {
                int end = s.indexOf(c, i + 1);
                int stop = end < 0 ? n : end + 1;
                out.add(VALUE, stop - i);
                i = stop;
            } else if (isNameChar(c)) {
                int end = i;
                while (end < n && isNameChar(s.charAt(end))) end++;
                boolean value = previousNonSpace(s, i) == '=';
                out.add(value ? VALUE : ATTRIBUTE, end - i);
                i = end;
            } else {
                out.add(PLAIN, 1);
                i++;
            }
        }
        return n;
    }

    private static void css(String s, Spans out) {
        int i = 0;
        int n = s.length();
        boolean propertyAllowed = !s.isEmpty() && Character.isWhitespace(s.charAt(0));
        while (i < n) {
            char c = s.charAt(i);
            if (s.startsWith("/*", i)) {
                int end = s.indexOf("*/", i + 2);
                int stop = end < 0 ? n : end + 2;
                out.add(COMMENT, stop - i);
                i = stop;
            } else if (c == '"' || c == '\'') {
                int end = s.indexOf(c, i + 1);
                int stop = end < 0 ? n : end + 1;
                out.add(VALUE, stop - i);
                i = stop;
            } else if (c == '@') {
                int end = i + 1;
                while (end < n && isCssNameChar(s.charAt(end))) end++;
                out.add(AT_RULE, end - i);
                i = end;
            } else if (propertyAllowed && isCssNameChar(c)) {
                int end = i;
                while (end < n && isCssNameChar(s.charAt(end))) end++;
                int colon = end;
                while (colon < n && s.charAt(colon) == ' ') colon++;
                out.add(colon < n && s.charAt(colon) == ':' ? PROPERTY : PLAIN, end - i);
                propertyAllowed = false;
                i = end;
            } else {
                if (c == '{' || c == ';') propertyAllowed = true;
                else if (!Character.isWhitespace(c)) propertyAllowed = false;
                out.add(PLAIN, 1);
                i++;
            }
        }
    }

    private static int entityEnd(String s, int amp) {
        int i = amp + 1;
        while (i < s.length() && i - amp <= 10 && (Character.isLetterOrDigit(s.charAt(i)) || s.charAt(i) == '#')) i++;
        return i < s.length() && s.charAt(i) == ';' && i > amp + 1 ? i + 1 : amp;
    }

    private static char previousNonSpace(String s, int i) {
        for (int j = i - 1; j >= 0; j--) {
            if (s.charAt(j) != ' ') return s.charAt(j);
        }
        return 0;
    }

    private static boolean isNameChar(char c) {
        return Character.isLetterOrDigit(c) || c == '-' || c == '_' || c == ':' || c == '.';
    }

    private static boolean isCssNameChar(char c) {
        return Character.isLetterOrDigit(c) || c == '-' || c == '_';
    }

    /** Collects spans, merging neighbours with the same style. */
    private static final class Spans {
        final List<Span> list = new ArrayList<>();

        void add(String style, int length) {
            if (length <= 0) return;
            if (!list.isEmpty() && list.getLast().style().equals(style)) {
                list.set(list.size() - 1, new Span(style, list.getLast().length() + length));
            } else {
                list.add(new Span(style, length));
            }
        }
    }
}
