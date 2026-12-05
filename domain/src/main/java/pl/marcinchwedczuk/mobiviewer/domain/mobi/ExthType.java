package pl.marcinchwedczuk.mobiviewer.domain.mobi;

import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Known EXTH record types. Help texts are in {@code Exth.help}, keyed by the type number.
 */
public record ExthType(int type, String name, Kind kind) {
    public enum Kind {
        /** Text in the book's text encoding. */
        STRING,
        /** Unsigned big-endian integer, as long as the data. */
        INTEGER,
        /** Binary data, shown as hex. */
        BINARY
    }

    private static final Map<Integer, ExthType> TYPES = Stream.of(
            new ExthType(1, "DRM Server ID", Kind.STRING),
            new ExthType(2, "DRM Commerce ID", Kind.STRING),
            new ExthType(3, "DRM eBookBase Book ID", Kind.STRING),
            new ExthType(100, "Author", Kind.STRING),
            new ExthType(101, "Publisher", Kind.STRING),
            new ExthType(102, "Imprint", Kind.STRING),
            new ExthType(103, "Description", Kind.STRING),
            new ExthType(104, "ISBN", Kind.STRING),
            new ExthType(105, "Subject", Kind.STRING),
            new ExthType(106, "Publishing Date", Kind.STRING),
            new ExthType(107, "Review", Kind.STRING),
            new ExthType(108, "Contributor", Kind.STRING),
            new ExthType(109, "Rights", Kind.STRING),
            new ExthType(110, "Subject Code", Kind.STRING),
            new ExthType(111, "Type", Kind.STRING),
            new ExthType(112, "Source", Kind.STRING),
            new ExthType(113, "ASIN", Kind.STRING),
            new ExthType(114, "Version Number", Kind.STRING),
            new ExthType(115, "Sample", Kind.INTEGER),
            new ExthType(116, "Start Reading", Kind.INTEGER),
            new ExthType(117, "Adult", Kind.STRING),
            new ExthType(118, "Retail Price", Kind.STRING),
            new ExthType(119, "Retail Price Currency", Kind.STRING),
            new ExthType(121, "KF8 Boundary Offset", Kind.INTEGER),
            new ExthType(122, "Fixed Layout", Kind.STRING),
            new ExthType(123, "Book Type", Kind.STRING),
            new ExthType(124, "Orientation Lock", Kind.STRING),
            new ExthType(125, "Resource Count", Kind.INTEGER),
            new ExthType(126, "Original Resolution", Kind.STRING),
            new ExthType(127, "Zero Gutter", Kind.STRING),
            new ExthType(128, "Zero Margin", Kind.STRING),
            new ExthType(129, "KF8 Cover URI", Kind.STRING),
            new ExthType(132, "Region Magnification", Kind.STRING),
            new ExthType(200, "Dictionary Short Name", Kind.STRING),
            new ExthType(201, "Cover Offset", Kind.INTEGER),
            new ExthType(202, "Thumbnail Offset", Kind.INTEGER),
            new ExthType(203, "Has Fake Cover", Kind.INTEGER),
            new ExthType(204, "Creator Software", Kind.INTEGER),
            new ExthType(205, "Creator Major Version", Kind.INTEGER),
            new ExthType(206, "Creator Minor Version", Kind.INTEGER),
            new ExthType(207, "Creator Build Number", Kind.INTEGER),
            new ExthType(208, "Watermark", Kind.BINARY),
            new ExthType(209, "Tamper Proof Keys", Kind.BINARY),
            new ExthType(300, "Font Signature", Kind.BINARY),
            new ExthType(401, "Clipping Limit", Kind.INTEGER),
            new ExthType(402, "Publisher Limit", Kind.INTEGER),
            new ExthType(404, "Text-to-Speech Disabled", Kind.INTEGER),
            new ExthType(405, "Rental", Kind.INTEGER),
            new ExthType(406, "Rental Expiration Date", Kind.INTEGER),
            new ExthType(501, "Document Type", Kind.STRING),
            new ExthType(502, "Last Update Time", Kind.STRING),
            new ExthType(503, "Updated Title", Kind.STRING),
            new ExthType(504, "ASIN", Kind.STRING),
            new ExthType(524, "Language", Kind.STRING),
            new ExthType(525, "Primary Writing Mode", Kind.STRING),
            new ExthType(527, "Page Progression Direction", Kind.STRING),
            new ExthType(528, "Override Kindle Fonts", Kind.STRING),
            new ExthType(529, "Original Source Description", Kind.STRING),
            new ExthType(534, "Input Source Type", Kind.STRING),
            new ExthType(535, "Creator Build Tag", Kind.STRING)
    ).collect(Collectors.toUnmodifiableMap(ExthType::type, Function.identity()));

    public static Optional<ExthType> of(int type) {
        return Optional.ofNullable(TYPES.get(type));
    }

    static Map<Integer, ExthType> all() {
        return TYPES;
    }
}
