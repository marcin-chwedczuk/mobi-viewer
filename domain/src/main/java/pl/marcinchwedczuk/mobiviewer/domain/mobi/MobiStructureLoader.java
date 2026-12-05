package pl.marcinchwedczuk.mobiviewer.domain.mobi;

import pl.marcinchwedczuk.mobiviewer.domain.io.Formats;
import pl.marcinchwedczuk.mobiviewer.domain.io.InvalidFileException;
import pl.marcinchwedczuk.mobiviewer.domain.palmdb.PalmDatabase;
import pl.marcinchwedczuk.mobiviewer.domain.palmdb.RecordEntry;
import pl.marcinchwedczuk.mobiviewer.domain.structure.*;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Builds the structure tree of a MOBI / AZW / AZW3 file. */
public final class MobiStructureLoader implements StructureLoader {
    @Override
    public StructureNode load(Path file) throws IOException {
        return build(file.getFileName().toString(), ByteBuffer.wrap(Files.readAllBytes(file)));
    }

    public static StructureNode build(String fileName, ByteBuffer file) throws InvalidFileException {
        PalmDatabase db = PalmDatabase.parse(file);

        List<RecordKind> kinds = new ArrayList<>();
        for (RecordEntry entry : db.records()) kinds.add(RecordKind.detect(entry.index(), db.recordData(entry.index())));

        return StructureNode.group(fileName, List.of(
                StructureNode.leaf("PalmDB Header", new HeaderContent(db.headerFields())),
                StructureNode.leaf("Record List (%,d)".formatted(db.records().size()), recordList(db, kinds)),
                StructureNode.group("Records", records(db, kinds))));
    }

    private static TableContent recordList(PalmDatabase db, List<RecordKind> kinds) {
        List<List<String>> rows = new ArrayList<>();
        for (RecordEntry e : db.records()) {
            rows.add(List.of(
                    Integer.toString(e.index()),
                    Formats.hex32(e.offset()),
                    Formats.decimal(e.size()),
                    Formats.hex8(e.attributes()),
                    Integer.toString(e.uniqueId()),
                    e.problem().map(p -> "INVALID: " + p).orElse(kinds.get(e.index()).label())));
        }
        return new TableContent(List.of("#", "Offset", "Size", "Attributes", "Unique ID", "Content"), rows);
    }

    private static List<StructureNode> records(PalmDatabase db, List<RecordKind> kinds) {
        List<StructureNode> nodes = new ArrayList<>();
        for (RecordEntry e : db.records()) {
            RecordKind kind = kinds.get(e.index());
            String title = "Record " + e.index() + (kind == RecordKind.UNKNOWN ? "" : " — " + kind.label());
            NodeContent content = e.problem().isPresent()
                    ? new EmptyContent("Record %d has an invalid offset (%s).".formatted(e.index(), e.problem().get()))
                    : new BinaryContent(e.offset(), db.recordData(e.index()));
            nodes.add(StructureNode.leaf(title, content));
        }
        return nodes;
    }
}
