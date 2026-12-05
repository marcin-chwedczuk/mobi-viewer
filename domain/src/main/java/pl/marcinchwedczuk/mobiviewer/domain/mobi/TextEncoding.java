package pl.marcinchwedczuk.mobiviewer.domain.mobi;

import pl.marcinchwedczuk.mobiviewer.domain.io.Formats;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

/** Maps the MOBI header's text encoding code page to a charset. */
final class TextEncoding {
    private TextEncoding() { }

    /** UTF-8 for 65001, otherwise CP1252 (the only other value used in practice). */
    static Charset charset(long codePage) {
        return codePage == MobiHeader.ENCODING_UTF8 ? StandardCharsets.UTF_8 : Formats.CP1252;
    }
}
