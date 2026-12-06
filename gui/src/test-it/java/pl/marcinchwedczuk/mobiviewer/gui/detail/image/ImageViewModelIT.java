package pl.marcinchwedczuk.mobiviewer.gui.detail.image;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testfx.api.FxToolkit;
import pl.marcinchwedczuk.mobiviewer.domain.structure.ImageContent;
import pl.marcinchwedczuk.mobiviewer.domain.structure.ImageFormat;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.util.zip.CRC32;
import java.util.zip.DeflaterOutputStream;

import static org.assertj.core.api.Assertions.assertThat;

public class ImageViewModelIT {
    @BeforeAll
    public static void toolkit() throws Exception {
        FxToolkit.registerPrimaryStage();
    }

    /** A valid black RGB PNG. */
    private static byte[] realPng(int width, int height) throws Exception {
        var raw = new ByteArrayOutputStream();
        for (int y = 0; y < height; y++) {
            raw.write(0); // filter: none
            raw.writeBytes(new byte[width * 3]);
        }
        var out = new ByteArrayOutputStream();
        out.writeBytes(new byte[] { (byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A });
        chunk(out, "IHDR", ByteBuffer.allocate(13).putInt(width).putInt(height).put(new byte[] { 8, 2, 0, 0, 0 }).array());
        var deflated = new ByteArrayOutputStream();
        try (var z = new DeflaterOutputStream(deflated)) {
            z.write(raw.toByteArray());
        }
        chunk(out, "IDAT", deflated.toByteArray());
        chunk(out, "IEND", new byte[0]);
        return out.toByteArray();
    }

    private static void chunk(ByteArrayOutputStream out, String type, byte[] data) {
        byte[] typeBytes = type.getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        CRC32 crc = new CRC32();
        crc.update(typeBytes);
        crc.update(data);
        out.writeBytes(ByteBuffer.allocate(4).putInt(data.length).array());
        out.writeBytes(typeBytes);
        out.writeBytes(data);
        out.writeBytes(ByteBuffer.allocate(4).putInt((int) crc.getValue()).array());
    }

    @Test
    public void ordinary_image_is_decoded() throws Exception {
        var vm = new ImageViewModel(new ImageContent(ByteBuffer.wrap(realPng(30, 20)), ImageFormat.PNG));

        assertThat(vm.image()).isNotNull();
        assertThat(vm.problem()).isEmpty();
        assertThat(vm.info()).startsWith("PNG · 30 × 20 px · ");
    }

    @Test
    public void image_declaring_a_huge_size_is_not_decoded() throws Exception {
        byte[] png = realPng(30, 20);
        ByteBuffer.wrap(png).putInt(16, 50_000).putInt(20, 50_000); // IHDR width and height

        var vm = new ImageViewModel(new ImageContent(ByteBuffer.wrap(png), ImageFormat.PNG));

        assertThat(vm.image()).isNull();
        assertThat(vm.problem()).hasValueSatisfying(p -> assertThat(p).contains("too large"));
        assertThat(vm.info()).endsWith("not decoded");
    }

    @Test
    public void broken_image_data_is_reported() throws Exception {
        byte[] png = realPng(30, 20);
        for (int i = 40; i < png.length; i++) png[i] = (byte) 0xAB; // valid header, garbage data

        var vm = new ImageViewModel(new ImageContent(ByteBuffer.wrap(png), ImageFormat.PNG));

        assertThat(vm.image()).isNull();
        assertThat(vm.problem()).hasValue("The image cannot be decoded.");
    }
}
