package com.werkhaus.velvet.venue.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

class PlanImagesTest {

    static byte[] image(String format, int w, int h) throws IOException {
        var out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB), format, out);
        return out.toByteArray();
    }

    @Test
    void readsPngAndJpegSizes() throws IOException {
        assertThat(PlanImages.decode(image("png", 1600, 900))).isEqualTo(new PlanImages.Decoded("image/png", 1600, 900));
        assertThat(PlanImages.decode(image("jpg", 800, 1200))).isEqualTo(new PlanImages.Decoded("image/jpeg", 800, 1200));
    }

    @Test
    void refusesAnythingElse() throws IOException {
        assertThat(PlanImages.decode(image("gif", 10, 10))).isNull();
        assertThat(PlanImages.decode("<svg xmlns='http://www.w3.org/2000/svg'/>".getBytes(StandardCharsets.UTF_8))).isNull();
        assertThat(PlanImages.decode(new byte[] {(byte) 0x89, 'P', 'N', 'G'})).isNull();
    }
}
