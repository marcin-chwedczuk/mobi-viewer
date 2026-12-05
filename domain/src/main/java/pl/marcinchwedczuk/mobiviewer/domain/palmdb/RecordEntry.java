package pl.marcinchwedczuk.mobiviewer.domain.palmdb;

import java.util.Optional;

/**
 * An entry of the PalmDB record list.
 *
 * @param size    computed from the next record's offset (or the file length for the last record);
 *                0 when the offset is invalid
 * @param problem describes an invalid offset, if any
 */
public record RecordEntry(int index, long entryOffset, long offset, long size, int attributes, int uniqueId,
                          Optional<String> problem) {
}
