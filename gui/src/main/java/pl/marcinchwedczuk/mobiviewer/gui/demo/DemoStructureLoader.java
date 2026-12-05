package pl.marcinchwedczuk.mobiviewer.gui.demo;

import pl.marcinchwedczuk.mobiviewer.domain.structure.*;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Placeholder loader used until the real MOBI parser exists. Produces a fixed tree
 * that exercises every details view; only the "File Bytes" node shows real file data.
 */
public final class DemoStructureLoader implements StructureLoader {
    private static final int MAX_PREVIEW_BYTES = 64 * 1024;

    @Override
    public StructureNode load(Path file) throws IOException {
        byte[] preview;
        try (InputStream in = Files.newInputStream(file)) {
            preview = in.readNBytes(MAX_PREVIEW_BYTES);
        }

        return StructureNode.group(file.getFileName() + " (demo data)", List.of(
                StructureNode.leaf("PalmDB Header", palmDbHeader()),
                StructureNode.leaf("Record List (8)", recordList()),
                StructureNode.group("MOBI 6", List.of(
                        StructureNode.group("Record 0", List.of(
                                StructureNode.leaf("PalmDOC Header", palmDocHeader()),
                                StructureNode.leaf("EXTH Header", exthRecords()))),
                        StructureNode.group("Text", List.of(
                                StructureNode.leaf("Book HTML", bookHtml()))),
                        StructureNode.group("Images", List.of(
                                StructureNode.leaf("Record 163 — PNG (cover)", new ImageContent(
                                        ByteBuffer.wrap(DemoImage.png(480, 640)), ImageFormat.PNG)),
                                StructureNode.leaf("Record 164 — PNG", new ImageContent(
                                        ByteBuffer.wrap(DemoImage.png(1600, 1200)), ImageFormat.PNG)),
                                StructureNode.leaf("Record 165 — broken JPEG", new ImageContent(
                                        ByteBuffer.wrap(new byte[] { (byte) 0xFF, (byte) 0xD8, 1, 2, 3 }),
                                        ImageFormat.JPEG)))))),
                StructureNode.leaf("RESC", new TextContent(RESC_XML, TextLanguage.XML)),
                StructureNode.leaf(
                        "File Bytes (first %,d)".formatted(preview.length),
                        new BinaryContent(0, ByteBuffer.wrap(preview)))));
    }

    private static HeaderContent palmDbHeader() {
        return new HeaderBuilder(0, 78)
                .text("Name", 32, "Inwazja_jaszczurow",
                        "<p>Database name, zero padded to 32 bytes. Usually a shortened book title "
                        + "with spaces replaced by underscores.</p>"
                        + "<p>The real title is stored in the <b>MOBI header</b> (<i>Full Name</i>) "
                        + "and in EXTH record <code>503</code>.</p>")
                .u16("Attributes", 0, "0x0000", "<p>Palm database attribute flags. Usually <code>0</code>.</p>")
                .u16("Version", 0, "0", "<p>File version. Usually <code>0</code>.</p>")
                .u32("Creation Date", 0x6904_2A1C, "2025-10-31 01:12:28 (Unix epoch)",
                        "<p>Seconds since an epoch:</p><ul>"
                        + "<li>if the highest bit is <b>set</b>: since 1904-01-01 (Palm OS epoch, unsigned)</li>"
                        + "<li>otherwise: since 1970-01-01 (Unix epoch) &ndash; used by calibre and KindleGen</li>"
                        + "</ul>")
                .u32("Modification Date", 0x6904_2A1C, "2025-10-31 01:12:28 (Unix epoch)",
                        "<p>Same format as <i>Creation Date</i>.</p>")
                .u32("Last Backup Date", 0, "(never)", "<p>Same format as <i>Creation Date</i>.</p>")
                .u32("Modification Number", 0, "0", "")
                .u32("App Info ID", 0, "0", "<p>Offset of the application info block. Unused by MOBI.</p>")
                .u32("Sort Info ID", 0, "0", "<p>Offset of the sort info block. Unused by MOBI.</p>")
                .text("Type", 4, "BOOK", "<p>Together with <i>Creator</i> identifies the file type:</p><ul>"
                        + "<li><code>BOOKMOBI</code> &ndash; Mobipocket / Kindle book</li>"
                        + "<li><code>TEXtREAd</code> &ndash; PalmDOC text</li></ul>")
                .text("Creator", 4, "MOBI", "<p>See <i>Type</i>.</p>")
                .u32("Unique ID Seed", 797, "797", "<p>Used internally to generate unique record IDs.</p>")
                .u32("Next Record List ID", 0, "0", "<p>Always <code>0</code> in files.</p>")
                .u16("Number of Records", 398, "398",
                        "<p>Number of entries in the record list that follows this header.</p>")
                .build();
    }

    private static HeaderContent palmDocHeader() {
        return new HeaderBuilder(0x0CC0, 16)
                .u16("Compression", 2, "2 (PalmDOC)", "<p>Compression of the text records:</p><ul>"
                        + "<li><code>1</code> &ndash; none</li>"
                        + "<li><code>2</code> &ndash; PalmDOC (LZ77 variant)</li>"
                        + "<li><code>17480</code> &ndash; HUFF/CDIC (Huffman)</li></ul>")
                .u16("Unused", 0, "0", "<p>Always zero.</p>")
                .u32("Text Length", 643_987, "643,987", "<p>Uncompressed length of the book text.</p>")
                .u16("Record Count", 158, "158", "<p>Number of text records.</p>")
                .u16("Record Size", 4096, "4,096",
                        "<p>Maximum uncompressed size of a text record. Always <code>4096</code>.</p>")
                .u16("Encryption Type", 0, "0 (none)", "<ul><li><code>0</code> &ndash; no encryption</li>"
                        + "<li><code>1</code> &ndash; old Mobipocket encryption</li>"
                        + "<li><code>2</code> &ndash; Mobipocket encryption</li></ul>")
                .u16("Unknown", 0, "0", "")
                .build();
    }

    private static TableContent recordList() {
        String[][] records = {
                { "0", "0x00000CC0", "8,524", "0x00", "0", "MOBI header" },
                { "1", "0x00002E0C", "2,091", "0x00", "2", "Text" },
                { "2", "0x00003637", "2,140", "0x00", "4", "Text" },
                { "159", "0x0009D1F0", "1", "0x00", "318", "Padding" },
                { "160", "0x0009D1F1", "512", "0x00", "320", "INDX" },
                { "163", "0x0009E400", "61,234", "0x00", "326", "JPEG" },
                { "175", "0x0011A010", "36", "0x00", "350", "FLIS" },
                { "397", "0x0015A00E", "4", "0x00", "794", "EOF" },
        };
        List<List<String>> rows = new ArrayList<>();
        for (String[] record : records) rows.add(List.of(record));
        return new TableContent(List.of("#", "Offset", "Size", "Attributes", "Unique ID", "Type"), rows);
    }

    private static TableContent exthRecords() {
        return new TableContent(List.of("Type", "Name", "Value"), List.of(
                List.of("100", "Author", "Karel Čapek"),
                List.of("101", "Publisher", "Fundacja Nowoczesna Polska"),
                List.of("106", "Publishing Date", "2021-09-29T00:00:00+00:00"),
                List.of("121", "KF8 Boundary Offset", "178"),
                List.of("201", "Cover Offset", "4"),
                List.of("503", "Updated Title", "Inwazja jaszczurów"),
                List.of("524", "Language", "pl")));
    }

    private static TextContent bookHtml() {
        return new TextContent("""
                <html><head><guide><reference type="toc" title="Spis treści" filepos=0000001234 /></guide></head>
                <body>
                <!-- HTML is always shown as source code. It is never rendered or executed: -->
                <script>alert('This must never run');</script>
                <p width="0" align="center"><font size="+2"><b>Inwazja jaszczurów</b></font></p>
                <p height="1em" width="0">Karel Čapek</p>
                <mbp:pagebreak/>
                <p>Lorem ipsum dolor sit amet, consectetur adipiscing elit, sed do eiusmod tempor incididunt ut labore et dolore magna aliqua. Ut enim ad minim veniam, quis nostrud exercitation ullamco laboris nisi ut aliquip ex ea commodo consequat.</p>
                <img recindex="00001" />
                </body></html>
                """, TextLanguage.HTML);
    }

    private static final String RESC_XML = """
            <?xml version="1.0" encoding="UTF-8"?>
            <package version="2.0" xmlns="http://www.idpf.org/2007/opf" unique-identifier="uid">
              <metadata/>
              <spine toc="ncx">
                <itemref idref="x_titlepage" properties="calibre:title-page"/>
                <itemref idref="x_chapter_1"/>
              </spine>
            </package>
            """;

    /** Builds fields over a synthetic big-endian buffer, so offsets and raw bytes are consistent. */
    private static final class HeaderBuilder {
        private final long baseOffset;
        private final ByteBuffer buffer;
        private final List<Field> fields = new ArrayList<>();

        HeaderBuilder(long baseOffset, int size) {
            this.baseOffset = baseOffset;
            this.buffer = ByteBuffer.allocate(size);
        }

        HeaderBuilder u16(String name, int raw, String value, String help) {
            int start = buffer.position();
            buffer.putShort((short) raw);
            return add(name, start, value, help);
        }

        HeaderBuilder u32(String name, int raw, String value, String help) {
            int start = buffer.position();
            buffer.putInt(raw);
            return add(name, start, value, help);
        }

        HeaderBuilder text(String name, int size, String value, String help) {
            int start = buffer.position();
            byte[] bytes = value.getBytes(StandardCharsets.US_ASCII);
            buffer.put(bytes, 0, Math.min(size, bytes.length));
            buffer.position(start + size);
            return add(name, start, '"' + value + '"', help);
        }

        private HeaderBuilder add(String name, int start, String value, String help) {
            fields.add(new Field(name, baseOffset + start,
                    buffer.slice(start, buffer.position() - start), value, help));
            return this;
        }

        HeaderContent build() {
            return new HeaderContent(fields);
        }
    }
}
