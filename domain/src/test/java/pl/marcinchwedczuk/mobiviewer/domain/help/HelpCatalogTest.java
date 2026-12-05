package pl.marcinchwedczuk.mobiviewer.domain.help;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class HelpCatalogTest {
    @Test
    void parses_entries_and_ignores_preamble() {
        HelpCatalog help = HelpCatalog.parse("""
                Comment before entries.
                ## Name
                <p>Database name.</p>

                ## Type
                <p>Line 1</p>
                <p>Line 2</p>
                """);

        assertThat(help.fieldNames()).containsExactly("Name", "Type");
        assertThat(help.get("Name")).isEqualTo("<p>Database name.</p>");
        assertThat(help.get("Type")).isEqualTo("<p>Line 1</p>\n<p>Line 2</p>");
        assertThat(help.get("Missing")).isEmpty();
    }

    @Test
    void rejects_duplicates() {
        assertThatThrownBy(() -> HelpCatalog.parse("## A\nx\n## A\ny"))
                .hasMessageContaining("Duplicate help entry: A");
    }
}
