package pl.marcinchwedczuk.mobiviewer.domain.mobi;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class Kf8PartsTest {
    static final String SKEL = "<html><body></body></html>"; // fragments go before </body>, at 12
    static final int BODY = SKEL.indexOf("</body>");

    private static IndxRecord.Entry entry(String ident, Map<Integer, List<Long>> values) {
        return new IndxRecord.Entry(0, ident, values, 0, 0);
    }

    private static MobiIndex skeletons(long[]... skeletons) {
        List<IndxRecord.Entry> entries = new ArrayList<>();
        for (int i = 0; i < skeletons.length; i++) {
            long[] s = skeletons[i]; // fragment count, start, length
            entries.add(entry("SKEL%010d".formatted(i), Map.of(1, List.of(s[0], s[0]), 6, List.of(s[1], s[2], s[1], s[2]))));
        }
        return new MobiIndex("Skeleton Index", IndexKind.SKELETON, 0, List.of(), entries, Map.of(), List.of("1", "6"), List.of());
    }

    private static MobiIndex fragments(long[]... fragments) {
        List<IndxRecord.Entry> entries = new ArrayList<>();
        for (int i = 0; i < fragments.length; i++) {
            long[] f = fragments[i]; // insert position, skeleton, length
            entries.add(entry("%010d".formatted(f[0]),
                    Map.of(2, List.of((long) i), 3, List.of(f[1]), 4, List.of((long) i), 6, List.of(0L, f[2]))));
        }
        return new MobiIndex("Fragment Index", IndexKind.FRAGMENT, 0, List.of(), entries,
                Map.of(0L, "P-//*[@aid='0']", 1L, "P-//*[@aid='1A']", 2L, "P-//*[@aid='2B']"), List.of("2", "3", "4", "6"), List.of());
    }

    private static Kf8Parts build(MobiIndex skeletons, MobiIndex fragments, String flow0) {
        return Kf8Parts.build(skeletons, fragments, flow0.getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8);
    }

    @Test
    void fragments_are_inserted_into_their_skeletons() {
        // Part 0: skeleton, then fragments A and B; B is inserted after A (positions count in the growing part).
        // Part 1: skeleton, then fragment C.
        String flow0 = SKEL + "<p>A</p>" + "<p>B</p>" + SKEL + "<p>C</p>";
        int part1 = SKEL.length() + 16;
        Kf8Parts parts = build(
                skeletons(new long[] { 2, 0, SKEL.length() }, new long[] { 1, part1, SKEL.length() }),
                fragments(new long[] { BODY, 0, 8 }, new long[] { BODY + 8, 0, 8 }, new long[] { part1 + BODY, 1, 8 }),
                flow0);

        assertThat(parts.problems()).isEmpty();
        assertThat(parts.parts()).extracting(Kf8Parts.Part::html).containsExactly(
                "<html><body><p>A</p><p>B</p></body></html>",
                "<html><body><p>C</p></body></html>");
        assertThat(parts.parts()).extracting(Kf8Parts.Part::aid).containsExactly("0", "2B");
        assertThat(parts.parts().get(1).start()).isEqualTo(part1);
        assertThat(parts.parts().get(1).end()).isEqualTo(flow0.length());
        assertThat(parts.table().rows().getFirst()).containsExactly("0", "SKEL0000000000", "0", "42", "2", "0", "42");
    }

    @Test
    void insert_position_inside_a_tag_is_reported() {
        String flow0 = SKEL + "<p>A</p>";
        Kf8Parts parts = build(skeletons(new long[] { 1, 0, SKEL.length() }), fragments(new long[] { 3, 0, 8 }), flow0);

        assertThat(parts.problems()).containsExactly("Fragment 0: insert position 3 falls inside a tag of skeleton SKEL0000000000.");
        assertThat(parts.parts()).hasSize(1);
    }

    @Test
    void unused_fragments_and_missing_fragments_are_reported() {
        String flow0 = SKEL + "<p>A</p>" + "<p>B</p>";
        assertThat(build(skeletons(new long[] { 1, 0, SKEL.length() }),
                fragments(new long[] { BODY, 0, 8 }, new long[] { BODY + 8, 0, 8 }), flow0).problems())
                .containsExactly("1 fragments are not used by any skeleton.");
        assertThat(build(skeletons(new long[] { 3, 0, SKEL.length() }),
                fragments(new long[] { BODY, 0, 8 }, new long[] { BODY + 8, 0, 8 }), flow0).problems())
                .containsExactly("Skeleton SKEL0000000000 declares 3 fragments, but the fragment index ends after 2.");
    }

    @Test
    void text_after_the_last_part_is_reported() {
        String flow0 = SKEL + "<p>A</p>" + "extra";
        assertThat(build(skeletons(new long[] { 1, 0, SKEL.length() }), fragments(new long[] { BODY, 0, 8 }), flow0).problems())
                .containsExactly("The parts end at 34, flow 0 ends at 39.");
    }

    @Test
    void fragment_outside_of_flow_is_reported() {
        String flow0 = SKEL + "<p>A</p>";
        assertThat(build(skeletons(new long[] { 1, 0, SKEL.length() }), fragments(new long[] { BODY, 0, 80 }), flow0).problems())
                .containsExactly("Fragment 0 (80 bytes at 26) is outside of flow 0.");
    }

    @Test
    void aid_is_taken_from_the_selector() {
        assertThat(Kf8Parts.aidOf("P-//*[@aid='1T140']")).isEqualTo("1T140");
        assertThat(Kf8Parts.aidOf("something else")).isEmpty();
    }
}
