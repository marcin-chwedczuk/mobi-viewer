package pl.marcinchwedczuk.mobiviewer.domain.mobi;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * Record type guessed from the record's first bytes. Records without a signature
 * (text, CNCX...) are {@link #UNKNOWN} until the MOBI headers are parsed.
 */
public enum RecordKind {
    MOBI_HEADERS("MOBI headers"),
    BOUNDARY("BOUNDARY"),
    EOF("EOF"),
    PADDING("Padding"),
    JPEG("JPEG"),
    PNG("PNG"),
    GIF("GIF"),
    BMP("BMP"),
    INDX("INDX"),
    HUFF("HUFF"),
    CDIC("CDIC"),
    FLIS("FLIS"),
    FCIS("FCIS"),
    FDST("FDST"),
    SRCS("SRCS"),
    CMET("CMET"),
    DATP("DATP"),
    RESC("RESC"),
    FONT("FONT"),
    AUDI("AUDI"),
    VIDE("VIDE"),
    UNKNOWN("Unknown");

    private static final Map<String, RecordKind> MAGICS = Map.ofEntries(
            Map.entry("INDX", INDX), Map.entry("HUFF", HUFF), Map.entry("CDIC", CDIC),
            Map.entry("FLIS", FLIS), Map.entry("FCIS", FCIS), Map.entry("FDST", FDST),
            Map.entry("SRCS", SRCS), Map.entry("CMET", CMET), Map.entry("DATP", DATP),
            Map.entry("RESC", RESC), Map.entry("FONT", FONT), Map.entry("AUDI", AUDI),
            Map.entry("VIDE", VIDE));

    private final String label;

    RecordKind(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    public static RecordKind detect(int index, ByteBuffer data) {
        int size = data.remaining();
        if (index == 0 || (size >= 20 && ascii(data, 16, 4).equals("MOBI"))) return MOBI_HEADERS;
        if (size >= 8 && ascii(data, 0, 8).equals("BOUNDARY")) return BOUNDARY;
        if (size == 4 && data.getInt(0) == 0xE98E0D0A) return EOF;
        if (size >= 3 && (data.get(0) & 0xFF) == 0xFF && (data.get(1) & 0xFF) == 0xD8 && (data.get(2) & 0xFF) == 0xFF) {
            return JPEG;
        }
        if (size >= 8 && data.getLong(0) == 0x89504E470D0A1A0AL) return PNG;
        if (size >= 6 && (ascii(data, 0, 6).equals("GIF87a") || ascii(data, 0, 6).equals("GIF89a"))) return GIF;
        if (size >= 14 && ascii(data, 0, 2).equals("BM") && Integer.reverseBytes(data.getInt(2)) == size) return BMP;
        if (size >= 4) {
            RecordKind kind = MAGICS.get(ascii(data, 0, 4));
            if (kind != null) return kind;
        }
        if (size <= 4 && allZero(data)) return PADDING;
        return UNKNOWN;
    }

    private static String ascii(ByteBuffer data, int start, int length) {
        byte[] bytes = new byte[length];
        data.get(start, bytes);
        return new String(bytes, StandardCharsets.ISO_8859_1);
    }

    private static boolean allZero(ByteBuffer data) {
        for (int i = 0; i < data.remaining(); i++) {
            if (data.get(i) != 0) return false;
        }
        return true;
    }
}
