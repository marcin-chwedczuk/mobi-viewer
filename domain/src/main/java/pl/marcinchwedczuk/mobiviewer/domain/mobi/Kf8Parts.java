package pl.marcinchwedczuk.mobiviewer.domain.mobi;

import pl.marcinchwedczuk.mobiviewer.domain.io.Formats;
import pl.marcinchwedczuk.mobiviewer.domain.structure.TableContent;

import java.io.ByteArrayOutputStream;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.List;

/**
 * The XHTML parts (files) of a KF8 book, rebuilt from flow 0 with the skeleton and fragment indexes.
 * <p>
 * Flow 0 holds, for each part, its skeleton (the frame of the file: {@code <html>}, {@code <head>}, an
 * empty {@code <body>}) directly followed by its fragments. Each fragment is inserted into the skeleton
 * at its insert position, which counts from the start of the skeleton in flow 0.
 *
 * @param problems inconsistencies found while rebuilding; the parts are still built as well as possible
 */
public record Kf8Parts(List<Part> parts, List<String> problems) {
    /**
     * @param start start of the skeleton in flow 0
     * @param end   end of the part's last fragment in flow 0
     * @param aid   the {@code aid} attribute selected by the first fragment
     */
    public record Part(int number, String skeleton, long start, long end, int fragmentCount, String aid, String html) { }

    /** A fragment, from the fragment index. */
    record Fragment(long insertPosition, String selector, long skeleton, long sequence, long start, long length) { }

    public Kf8Parts {
        parts = List.copyOf(parts);
        problems = List.copyOf(problems);
    }

    static Kf8Parts build(MobiIndex skeletons, MobiIndex fragmentIndex, byte[] flow0, Charset charset) {
        List<String> problems = new ArrayList<>();
        List<Fragment> fragments = new ArrayList<>();
        for (IndxRecord.Entry e : fragmentIndex.entries()) {
            long insert;
            try {
                insert = Long.parseLong(e.ident());
            } catch (NumberFormatException ex) {
                problems.add("Fragment %s: the insert position is not a number.".formatted(Formats.quoted(e.ident())));
                return new Kf8Parts(List.of(), problems);
            }
            List<Long> position = e.values().getOrDefault(6, List.of());
            if (position.size() < 2) {
                problems.add("Fragment %s has no position (tag 6).".formatted(e.ident()));
                return new Kf8Parts(List.of(), problems);
            }
            long selectorKey = first(e, 2);
            String selector = fragmentIndex.strings().getOrDefault(selectorKey, "");
            fragments.add(new Fragment(insert, selector, first(e, 3), first(e, 4), position.get(0), position.get(1)));
        }

        List<Part> parts = new ArrayList<>();
        int next = 0; // next fragment
        for (int number = 0; number < skeletons.entries().size(); number++) {
            IndxRecord.Entry skel = skeletons.entries().get(number);
            String name = skel.ident();
            long count = first(skel, 1);
            List<Long> position = skel.values().getOrDefault(6, List.of());
            if (position.size() < 2) {
                problems.add("Skeleton %s has no position (tag 6).".formatted(name));
                continue;
            }
            long skelStart = position.get(0), skelLength = position.get(1);
            if (skelStart + skelLength > flow0.length) {
                problems.add("Skeleton %s (%s–%s) is outside of flow 0 (%s bytes).".formatted(name,
                        Formats.decimal(skelStart), Formats.decimal(skelStart + skelLength), Formats.decimal(flow0.length)));
                continue;
            }
            var html = new ByteArrayOutputStream();
            html.write(flow0, (int) skelStart, (int) skelLength);
            byte[] built = html.toByteArray();
            long pointer = skelStart + skelLength;
            String aid = "";
            for (int i = 0; i < count; i++) {
                if (next >= fragments.size()) {
                    problems.add("Skeleton %s declares %d fragments, but the fragment index ends after %d."
                            .formatted(name, count, fragments.size()));
                    break;
                }
                Fragment f = fragments.get(next++);
                if (i == 0) aid = aidOf(f.selector());
                if (f.skeleton() != number) {
                    problems.add("Fragment %d belongs to skeleton %d, expected %d.".formatted(next - 1, f.skeleton(), number));
                }
                if (pointer + f.length() > flow0.length) {
                    problems.add("Fragment %d (%s bytes at %s) is outside of flow 0.".formatted(next - 1,
                            Formats.decimal(f.length()), Formats.decimal(pointer)));
                    break;
                }
                long insert = f.insertPosition() - skelStart;
                if (insert < 0 || insert > built.length) {
                    problems.add("Fragment %d: insert position %s is outside of skeleton %s.".formatted(next - 1,
                            Formats.decimal(f.insertPosition()), name));
                    break;
                }
                if (insideTag(built, (int) insert)) {
                    problems.add("Fragment %d: insert position %s falls inside a tag of skeleton %s.".formatted(next - 1,
                            Formats.decimal(f.insertPosition()), name));
                }
                var joined = new ByteArrayOutputStream(built.length + (int) f.length());
                joined.write(built, 0, (int) insert);
                joined.write(flow0, (int) pointer, (int) f.length());
                joined.write(built, (int) insert, built.length - (int) insert);
                built = joined.toByteArray();
                pointer += f.length();
            }
            parts.add(new Part(number, name, skelStart, pointer, (int) count, aid, new String(built, charset)));
        }
        if (next < fragments.size()) {
            problems.add("%d fragments are not used by any skeleton.".formatted(fragments.size() - next));
        }
        if (!parts.isEmpty() && problems.isEmpty() && parts.getLast().end() != flow0.length) {
            problems.add("The parts end at %s, flow 0 ends at %s.".formatted(
                    Formats.decimal(parts.getLast().end()), Formats.decimal(flow0.length)));
        }
        return new Kf8Parts(parts, problems);
    }

    private static long first(IndxRecord.Entry e, int tag) {
        List<Long> values = e.values().getOrDefault(tag, List.of());
        return values.isEmpty() ? -1 : values.getFirst();
    }

    /** {@code P-//*[@aid='1T140']} gives {@code 1T140}. */
    static String aidOf(String selector) {
        int start = selector.indexOf("@aid='");
        int end = selector.lastIndexOf("']");
        return start >= 0 && end > start + 6 ? selector.substring(start + 6, end) : "";
    }

    /** True when the position is between {@code <} and {@code >} of a tag. */
    static boolean insideTag(byte[] html, int position) {
        for (int i = position - 1; i >= 0; i--) {
            if (html[i] == '>') return false;
            if (html[i] == '<') return true;
        }
        return false;
    }

    public TableContent table() {
        List<List<String>> rows = new ArrayList<>();
        for (Part p : parts) {
            rows.add(List.of(Integer.toString(p.number()), p.skeleton(), Formats.decimal(p.start()),
                    Formats.decimal(p.end()), Integer.toString(p.fragmentCount()), p.aid(),
                    Formats.decimal(p.html().length())));
        }
        return new TableContent(List.of("Part", "Skeleton", "Start", "End", "Fragments", "First aid", "Characters"), rows);
    }
}
