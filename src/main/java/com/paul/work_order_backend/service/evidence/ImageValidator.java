package com.paul.work_order_backend.service.evidence;

import com.paul.work_order_backend.common.ApiException;
import com.paul.work_order_backend.common.ErrorCode;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Iterator;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import org.springframework.stereotype.Component;

@Component
public class ImageValidator {

    public static final long MAX_BYTES = 5_242_880L;
    public static final long MAX_PIXELS = 20_000_000L;

    public void validateImageBytes(byte[] bytes, String expectedContentType, long expectedSizeBytes) {
        if (bytes == null || bytes.length == 0 || bytes.length > MAX_BYTES) {
            throw ApiException.validation(ErrorCode.INVALID_IMAGE, "imageKeys",
                    "Kích thước ảnh không hợp lệ (1 đến 5.242.880 byte).");
        }
        if (bytes.length != expectedSizeBytes) {
            throw ApiException.validation(ErrorCode.INVALID_IMAGE, "imageKeys",
                    "Kích thước tệp thực tế không khớp khai báo ở T09.");
        }

        String actualFormat = detectMagicFormat(bytes);
        if (actualFormat == null) {
            throw ApiException.validation(ErrorCode.INVALID_IMAGE, "imageKeys",
                    "Tệp không phải định dạng ảnh JPEG hoặc PNG hợp lệ.");
        }
        if ("image/jpeg".equals(expectedContentType) && !"jpeg".equals(actualFormat)) {
            throw ApiException.validation(ErrorCode.INVALID_IMAGE, "imageKeys",
                    "Nội dung tệp không khớp định dạng JPEG.");
        }
        if ("image/png".equals(expectedContentType) && !"png".equals(actualFormat)) {
            throw ApiException.validation(ErrorCode.INVALID_IMAGE, "imageKeys",
                    "Nội dung tệp không khớp định dạng PNG.");
        }

        // Read dimensions from header BEFORE full decode
        try (ImageInputStream iis = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            if (iis == null) {
                throw ApiException.validation(ErrorCode.INVALID_IMAGE, "imageKeys", "Không thể đọc header ảnh.");
            }
            Iterator<ImageReader> readers = ImageIO.getImageReaders(iis);
            if (!readers.hasNext()) {
                throw ApiException.validation(ErrorCode.INVALID_IMAGE, "imageKeys", "Không nhận diện được định dạng ảnh.");
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(iis, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width <= 0 || height <= 0) {
                    throw ApiException.validation(ErrorCode.INVALID_IMAGE, "imageKeys",
                            "Chiều rộng và chiều cao ảnh phải là số dương.");
                }
                long pixels = (long) width * (long) height;
                if (pixels > MAX_PIXELS) {
                    throw ApiException.validation(ErrorCode.INVALID_IMAGE, "imageKeys",
                            "Kích thước ảnh vượt quá giới hạn 20.000.000 pixel (" + width + "x" + height + ").");
                }
                // Verify decodable after header bounds pass
                BufferedImage decoded = reader.read(0);
                if (decoded == null) {
                    throw ApiException.validation(ErrorCode.INVALID_IMAGE, "imageKeys", "Không thể giải mã nội dung ảnh.");
                }
            } finally {
                reader.dispose();
            }
        } catch (ApiException ex) {
            throw ex;
        } catch (IOException | RuntimeException ex) {
            throw ApiException.validation(ErrorCode.INVALID_IMAGE, "imageKeys",
                    "Ảnh bị hỏng hoặc không thể giải mã.");
        }
    }

    private String detectMagicFormat(byte[] data) {
        if (data.length >= 3
                && (data[0] & 0xFF) == 0xFF
                && (data[1] & 0xFF) == 0xD8
                && (data[2] & 0xFF) == 0xFF) {
            return "jpeg";
        }
        if (data.length >= 8
                && (data[0] & 0xFF) == 0x89
                && data[1] == 0x50
                && data[2] == 0x4E
                && data[3] == 0x47
                && data[4] == 0x0D
                && data[5] == 0x0A
                && data[6] == 0x1A
                && data[7] == 0x0A) {
            return "png";
        }
        return null;
    }
}
