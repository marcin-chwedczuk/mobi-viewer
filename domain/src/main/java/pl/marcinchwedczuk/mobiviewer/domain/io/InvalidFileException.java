package pl.marcinchwedczuk.mobiviewer.domain.io;

import java.io.IOException;

/** The file is not a valid PalmDB / MOBI file, or is damaged. */
public class InvalidFileException extends IOException {
    public InvalidFileException(String message) {
        super(message);
    }
}
