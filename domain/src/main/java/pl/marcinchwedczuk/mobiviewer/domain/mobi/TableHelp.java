package pl.marcinchwedczuk.mobiviewer.domain.mobi;

import pl.marcinchwedczuk.mobiviewer.domain.help.HelpCatalog;

/** Descriptions of the tables shown in the tree. */
final class TableHelp {
    private static final HelpCatalog HELP = HelpCatalog.load(TableHelp.class, "Tables.help");

    private TableHelp() { }

    static String get(String table) {
        return HELP.get(table);
    }

    static String entries(IndexKind kind) {
        return switch (kind) {
            case NCX -> HELP.get("NCX Entries");
            case FRAGMENT -> HELP.get("Fragment Entries");
            case SKELETON -> HELP.get("Skeleton Entries");
            case GUIDE -> HELP.get("Guide Entries");
            case ORTHOGRAPHIC -> HELP.get("Orthographic Entries");
            case INFLECTION -> HELP.get("Inflection Entries");
            case INFLECTION_ENDINGS -> HELP.get("Inflection Endings");
            case INDEX_NAMES -> HELP.get("Index Names");
            case HEADWORD_KEYS -> HELP.get("Headword Keys");
            case OTHER -> HELP.get("Index Entries");
        };
    }
}
