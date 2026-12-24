package com.paul.work_order_backend.evidence;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.paul.work_order_backend.common.ApiException;
import com.paul.work_order_backend.common.ErrorCode;
import com.paul.work_order_backend.service.evidence.ImageValidator;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

class ImageValidatorTest {

    private final ImageValidator validator = new ImageValidator();

    private byte[] createJpeg(int width, int height) throws Exception {
        BufferedImage img = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        ImageIO.write(img, "jpg", baos);
        return baos.toByteArray();
    }

    @Test
    void q11_shouldAllow20MPAndReject24MPAndInvalidBytes() throws Exception {
        byte[] ok20mp = createJpeg(5000, 4000);
        assertThatCode(() -> validator.validateImageBytes(ok20mp, "image/jpeg", ok20mp.length))
                .doesNotThrowAnyException();

        byte[] tooBig24mp = createJpeg(6000, 4000);
        assertThatThrownBy(() -> validator.validateImageBytes(tooBig24mp, "image/jpeg", tooBig24mp.length))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException apiEx = (ApiException) ex;
                    assert apiEx.getCode() == ErrorCode.INVALID_IMAGE;
                    assert !apiEx.getFieldErrors().isEmpty();
                    assert "imageKeys".equals(apiEx.getFieldErrors().getFirst().field());
                });

        // Fake bytes pretending to be JPEG
        byte[] fake = "not-a-real-image".getBytes();
        assertThatThrownBy(() -> validator.validateImageBytes(fake, "image/jpeg", fake.length))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.INVALID_IMAGE);
    }
}
