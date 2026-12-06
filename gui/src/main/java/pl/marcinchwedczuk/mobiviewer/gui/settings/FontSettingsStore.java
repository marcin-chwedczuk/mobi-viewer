package pl.marcinchwedczuk.mobiviewer.gui.settings;

import java.util.prefs.BackingStoreException;
import java.util.prefs.Preferences;

/** Keeps {@link FontSettings} between runs, in the user's Java preferences. */
public final class FontSettingsStore {
    static final String REGULAR_FAMILY = "font.regular.family", REGULAR_SIZE = "font.regular.size",
            MONO_FAMILY = "font.mono.family", MONO_SIZE = "font.mono.size";

    private final Preferences preferences;

    public FontSettingsStore(Preferences preferences) {
        this.preferences = preferences;
    }

    public FontSettings load() {
        FontSettings d = FontSettings.DEFAULTS;
        try {
            return new FontSettings(
                    preferences.get(REGULAR_FAMILY, d.regularFamily()), preferences.getInt(REGULAR_SIZE, d.regularSize()),
                    preferences.get(MONO_FAMILY, d.monoFamily()), preferences.getInt(MONO_SIZE, d.monoSize()));
        } catch (RuntimeException e) {
            return d; // unreadable preferences: start with the defaults
        }
    }

    public void save(FontSettings settings) {
        preferences.put(REGULAR_FAMILY, settings.regularFamily());
        preferences.putInt(REGULAR_SIZE, settings.regularSize());
        preferences.put(MONO_FAMILY, settings.monoFamily());
        preferences.putInt(MONO_SIZE, settings.monoSize());
        try {
            preferences.flush();
        } catch (BackingStoreException e) {
            // Not saved for the next run; the settings still apply now.
        }
    }
}
