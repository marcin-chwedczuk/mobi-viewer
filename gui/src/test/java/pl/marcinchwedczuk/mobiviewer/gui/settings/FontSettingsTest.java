package pl.marcinchwedczuk.mobiviewer.gui.settings;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.prefs.Preferences;

import static org.assertj.core.api.Assertions.assertThat;

class FontSettingsTest {
    private final Preferences preferences = Preferences.userRoot().node("mobi-viewer-test-" + System.nanoTime());

    @AfterEach
    void removePreferences() throws Exception {
        preferences.removeNode();
    }

    @Test
    void stylesheet_sets_both_fonts() {
        String css = new FontSettings("Helvetica Neue", 15, "Menlo", 11).css();

        assertThat(css).contains(".root { -fx-font-family: \"Helvetica Neue\"; -fx-font-size: 15px; }");
        assertThat(css).contains("-fx-font-family: \"Menlo\"; -fx-font-size: 11px;");
        assertThat(css).contains(".list-view.hex-lines { -fx-fixed-cell-size: 18px; }");
    }

    @Test
    void data_url_holds_the_stylesheet() {
        FontSettings settings = FontSettings.DEFAULTS;
        String url = settings.cssDataUrl();

        assertThat(url).startsWith("data:text/css;base64,");
        assertThat(new String(Base64.getDecoder().decode(url.substring(url.indexOf(',') + 1)), StandardCharsets.UTF_8))
                .isEqualTo(settings.css());
    }

    @Test
    void stored_values_cannot_break_out_of_the_stylesheet() {
        FontSettings settings = new FontSettings("x\"; } .root { -fx-rotate: 90", 1000, "\n\\", -3);

        assertThat(settings.regularFamily()).isEqualTo("x  .root  -fx-rotate: 90");
        assertThat(settings.monoFamily()).isEqualTo("Monospaced");
        assertThat(settings.regularSize()).isEqualTo(FontSettings.MAX_SIZE);
        assertThat(settings.monoSize()).isEqualTo(FontSettings.MIN_SIZE);
        assertThat(new FontSettings(null, 12, "", 12).regularFamily()).isEqualTo("System");
    }

    @Test
    void settings_are_kept_between_runs() {
        var store = new FontSettingsStore(preferences);
        assertThat(store.load()).isEqualTo(FontSettings.DEFAULTS);

        store.save(new FontSettings("Georgia", 16, "Courier New", 14));

        assertThat(new FontSettingsStore(preferences).load()).isEqualTo(new FontSettings("Georgia", 16, "Courier New", 14));
    }

    @Test
    void broken_stored_values_fall_back_to_defaults() {
        preferences.put(FontSettingsStore.REGULAR_SIZE, "big");
        preferences.put(FontSettingsStore.MONO_FAMILY, "\"");

        FontSettings loaded = new FontSettingsStore(preferences).load();

        assertThat(loaded.regularSize()).isEqualTo(FontSettings.DEFAULTS.regularSize());
        assertThat(loaded.monoFamily()).isEqualTo("Monospaced");
    }
}
