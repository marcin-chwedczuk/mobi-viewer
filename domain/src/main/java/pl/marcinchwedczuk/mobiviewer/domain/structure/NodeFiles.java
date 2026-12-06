package pl.marcinchwedczuk.mobiviewer.domain.structure;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

/** The bytes saved for nodes that are files (see {@link StructureNode#fileName()}). */
public final class NodeFiles {
    private NodeFiles() { }

    /** Whether {@link #bytes} gives bytes for the content (without computing them). */
    public static boolean hasBytes(NodeContent content) {
        return content instanceof ImageContent || content instanceof FontContent
                || content instanceof BinaryContent || content instanceof TextContent;
    }

    /** Images and fonts as stored (fonts decoded); text as UTF-8. Empty for other content. */
    public static Optional<byte[]> bytes(NodeContent content) {
        return switch (content) {
            case ImageContent c -> Optional.of(copy(c.data()));
            case FontContent c -> Optional.of(copy(c.data()));
            case BinaryContent c -> Optional.of(copy(c.data()));
            case TextContent c -> Optional.of(c.text().getBytes(StandardCharsets.UTF_8));
            default -> Optional.empty();
        };
    }

    /** The folder of an extracted book the file goes to: {@code images}, {@code fonts}, {@code styles} or {@code text}. */
    public static String folder(NodeContent content) {
        return switch (content) {
            case ImageContent c -> "images";
            case FontContent c -> "fonts";
            case TextContent c when c.language() == TextLanguage.CSS -> "styles";
            default -> "text";
        };
    }

    private static byte[] copy(ByteBuffer data) {
        byte[] bytes = new byte[data.remaining()];
        data.get(data.position(), bytes);
        return bytes;
    }
}
