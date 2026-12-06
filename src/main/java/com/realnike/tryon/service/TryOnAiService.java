
package com.realnike.tryon.service;

import okhttp3.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Service
public class TryOnAiService {

    @Value("${tryon.ai.url:http://127.0.0.1:5001}")
    private String aiUrl;

    @Value("${upload.path:uploads}")
    private String uploadPath;

    private final OkHttpClient client =
            new OkHttpClient.Builder()
                    .connectTimeout(15, TimeUnit.SECONDS)
                    .readTimeout(420, TimeUnit.SECONDS)
                    .writeTimeout(60, TimeUnit.SECONDS)
                    .callTimeout(480, TimeUnit.SECONDS)
                    .build();

    public String generateTryOn(
            String personImagePath,
            String garmentImagePath) {

        try {
            File personFile = new File(personImagePath);
            File garmentFile = new File(garmentImagePath);

            if (!personFile.isFile()) {
                throw new IllegalArgumentException(
                        "Không tìm thấy ảnh khách hàng");
            }

            if (!garmentFile.isFile()) {
                throw new IllegalArgumentException(
                        "Không tìm thấy ảnh sản phẩm");
            }

            MediaType mediaType =
                    MediaType.parse("application/octet-stream");

            MultipartBody body = new MultipartBody.Builder()
                    .setType(MultipartBody.FORM)
                    .addFormDataPart(
                            "person_image",
                            personFile.getName(),
                            RequestBody.create(personFile, mediaType)
                    )
                    .addFormDataPart(
                            "garment_image",
                            garmentFile.getName(),
                            RequestBody.create(garmentFile, mediaType)
                    )
                    .build();

            Request request = new Request.Builder()
                    .url(aiUrl + "/tryon")
                    .post(body)
                    .build();

            try (Response response =
                         client.newCall(request).execute()) {

                if (!response.isSuccessful()) {

                    String errorBody = response.body() == null
                            ? "Không có nội dung lỗi"
                            : response.body().string();

                    System.err.println(
                            "TRY-ON HTTP: " + response.code());

                    System.err.println(
                            "TRY-ON RESPONSE: " + errorBody);

                    throw new RuntimeException(response.code() == 504
                            ? "Máy chủ AI phản hồi quá chậm. Vui lòng thử lại sau."
                            : "AI thử đồ lỗi HTTP " + response.code());
                }

                if (response.body() == null) {
                    throw new RuntimeException(
                            "AI không trả về dữ liệu");
                }

                MediaType type = response.body().contentType();

                if (type == null
                        || !"image".equals(type.type())) {
                    throw new RuntimeException(
                            "AI không trả về hình ảnh hợp lệ");
                }

                byte[] imageBytes = response.body().bytes();

                String fileName =
                        UUID.randomUUID() + ".png";

                Path directory = Path.of(
                        uploadPath, "try-on", "result");

                Files.createDirectories(directory);

                Path target = directory.resolve(fileName);

                Files.write(target, imageBytes);

                return "/uploads/try-on/result/" + fileName;
            }

        } catch (Exception e) {
            throw new RuntimeException(
                    "Không thể thử đồ AI: " + e.getMessage(),
                    e
            );
        }
    }
}
