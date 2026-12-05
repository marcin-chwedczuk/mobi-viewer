package pl.marcinchwedczuk.mobiviewer.domain.structure;

import java.io.IOException;
import java.nio.file.Path;

/** Reads a file and describes its structure. */
public interface StructureLoader {
    StructureNode load(Path file) throws IOException;
}
