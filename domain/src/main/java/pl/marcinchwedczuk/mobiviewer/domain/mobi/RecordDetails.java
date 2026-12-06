package pl.marcinchwedczuk.mobiviewer.domain.mobi;

import pl.marcinchwedczuk.mobiviewer.domain.io.Formats;
import pl.marcinchwedczuk.mobiviewer.domain.io.InvalidFileException;
import pl.marcinchwedczuk.mobiviewer.domain.palmdb.PalmDatabase;
import pl.marcinchwedczuk.mobiviewer.domain.palmdb.RecordEntry;
import pl.marcinchwedczuk.mobiviewer.domain.structure.BinaryContent;
import pl.marcinchwedczuk.mobiviewer.domain.structure.EmptyContent;
import pl.marcinchwedczuk.mobiviewer.domain.structure.Field;
import pl.marcinchwedczuk.mobiviewer.domain.structure.FontContent;
import pl.marcinchwedczuk.mobiviewer.domain.structure.HeaderContent;
import pl.marcinchwedczuk.mobiviewer.domain.structure.ImageContent;
import pl.marcinchwedczuk.mobiviewer.domain.structure.ImageFormat;
import pl.marcinchwedczuk.mobiviewer.domain.structure.StructureNode;
import pl.marcinchwedczuk.mobiviewer.domain.structure.TextContent;
import pl.marcinchwedczuk.mobiviewer.domain.structure.TextLanguage;

import java.nio.ByteBuffer;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Child nodes of records that are not text, HUFF/CDIC or index records: their layout and decoded content. */
final class RecordDetails {
    /**
     * What some records are checked against or refer to.
     *
     * @param textLength PalmDOC Text Length (FCIS repeats it)
     * @param bookText   the decompressed book text, divided into flows by FDST
     */
    record Context(long textLength, Optional<byte[]> bookText, Charset charset) {
        static final Context NONE = new Context(-1, Optional.empty(), StandardCharsets.UTF_8);
    }

    private RecordDetails() { }

    static List<StructureNode> children(PalmDatabase db, int index, RecordKind kind, Context context) {
        RecordEntry entry = db.records().get(index);
        if (entry.problem().isPresent()) return List.of();
        ByteBuffer file = db.file();
        int start = (int) entry.offset();
        int end = (int) (entry.offset() + entry.size());
        try {
            return switch (kind) {
                case JPEG, PNG, GIF, BMP -> List.of(StructureNode.leaf("Image",
                        new ImageContent(db.recordData(index), ImageFormat.valueOf(kind.name())))
                        .withFileName("image%05d.%s".formatted(index, imageExtension(kind))));
                case FLIS -> layout(SmallRecords.flis(file, start, end));
                case FCIS -> layout(SmallRecords.fcis(file, start, end, context.textLength()));
                case DATP -> layout(SmallRecords.datp(file, start, end));
                case BOUNDARY -> layout(SmallRecords.boundary(file, start, end));
                case EOF -> layout(SmallRecords.eof(file, start, end));
                case PADDING -> layout(SmallRecords.padding(file, start, end));
                case FDST -> fdst(FdstRecord.parse(file, start, end), context);
                case RESC -> {
                    RescRecord resc = RescRecord.parse(file, start, end);
                    yield List.of(layoutNode(resc.fields()),
                            StructureNode.leaf("Resources XML", new TextContent(resc.xml(), TextLanguage.XML)));
                }
                case FONT -> font(FontRecord.parse(file, start, end), index);
                default -> List.of();
            };
        } catch (InvalidFileException e) {
            return List.of(StructureNode.leaf("Error", new EmptyContent(e.getMessage())));
        }
    }

    private static List<StructureNode> layout(List<Field> fields) {
        return List.of(layoutNode(fields));
    }

    private static StructureNode layoutNode(List<Field> fields) {
        return StructureNode.leaf("Record Layout", new HeaderContent(fields));
    }

    /** The FDST layout, and the text of each flow when the book text is available. */
    private static List<StructureNode> fdst(FdstRecord fdst, Context context) {
        List<StructureNode> nodes = new ArrayList<>(List.of(layoutNode(fdst.fields())));
        if (context.bookText().isEmpty()) return nodes;
        byte[] text = context.bookText().get();
        for (int i = 0; i < fdst.flows().size(); i++) {
            FdstRecord.Flow flow = fdst.flows().get(i);
            if (flow.end() > text.length) {
                nodes.add(StructureNode.leaf("Error", new EmptyContent("Flow %d (%s–%s) is outside of the book text (%s bytes)."
                        .formatted(i, Formats.decimal(flow.start()), Formats.decimal(flow.end()), Formats.decimal(text.length)))));
                continue;
            }
            String content = new String(text, (int) flow.start(), (int) flow.length(), context.charset());
            String trimmed = content.stripLeading();
            boolean svg = i > 0 && (trimmed.startsWith("<svg") || trimmed.startsWith("<?xml"));
            String kind = i == 0 ? "HTML" : svg ? "SVG" : "CSS";
            TextLanguage language = i == 0 ? TextLanguage.HTML : svg ? TextLanguage.XML : TextLanguage.CSS;
            StructureNode node = StructureNode.leaf("Flow %d — %s".formatted(i, kind), new TextContent(content, language));
            // Flow 0 is the raw HTML of the whole book; its files are the XHTML parts.
            nodes.add(i == 0 ? node : node.withFileName("flow%04d.%s".formatted(i, svg ? "svg" : "css")));
        }
        return nodes;
    }

    private static String imageExtension(RecordKind kind) {
        return switch (kind) {
            case JPEG -> "jpg";
            case PNG -> "png";
            case GIF -> "gif";
            default -> "bmp";
        };
    }

    /** E.g. {@code ttf} for a TrueType font; {@code bin} when the format is not known. */
    static String fontExtension(String type) {
        return switch (type) {
            case "TrueType" -> "ttf";
            case "OpenType (CFF)" -> "otf";
            case "WOFF" -> "woff";
            case "WOFF2" -> "woff2";
            default -> "bin";
        };
    }

    private static List<StructureNode> font(FontRecord font, int index) {
        List<StructureNode> nodes = new ArrayList<>(List.of(layoutNode(font.fields())));
        font.font().ifPresent(bytes -> nodes.add(StructureNode.leaf(
                "Decoded Font (%s)".formatted(FontRecord.fontType(bytes)),
                new FontContent(ByteBuffer.wrap(bytes), FontRecord.fontType(bytes)))
                .withFileName("font%05d.%s".formatted(index, fontExtension(FontRecord.fontType(bytes))))));
        font.problem().ifPresent(p -> nodes.add(StructureNode.leaf("Error", new EmptyContent(p))));
        return nodes;
    }
}
