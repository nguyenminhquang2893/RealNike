
package com.realnike.ai.service;

import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.util.List;
import java.util.Map;

@Service
public class GeminiService {

    private static final Logger log =
            LoggerFactory.getLogger(GeminiService.class);

    @Value("${gemini.api.key:}")
    private String apiKey;

    @Value("${gemini.model:gemini-2.5-flash}")
    private String model;

    private final RestClient client = RestClient.builder()
            .baseUrl("https://generativelanguage.googleapis.com")
            .build();

    public String ask(String prompt) {

        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException(
                    "Chưa cấu hình GEMINI_API_KEY");
        }

        if (prompt == null || prompt.isBlank()) {
            throw new IllegalArgumentException(
                    "Nội dung câu hỏi không được để trống");
        }

        String modelName = model.trim()
                .replaceFirst("^models/", "");

        var body = Map.of(
                "contents", List.of(
                        Map.of(
                                "role", "user",
                                "parts", List.of(
                                        Map.of("text", prompt)
                                )
                        )
                )
        );

        try {

            log.info("Calling Gemini model: {}", modelName);

            JsonNode response = client.post()
                    .uri("/v1beta/models/" + modelName
                            + ":generateContent")
                    .header("x-goog-api-key", apiKey.trim())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(JsonNode.class);

            if (response == null) {
                throw new IllegalStateException(
                        "Gemini không phản hồi");
            }

            JsonNode parts = response.path("candidates")
                    .path(0)
                    .path("content")
                    .path("parts");

            StringBuilder answer = new StringBuilder();

            for (JsonNode part : parts) {
                if (!part.path("thought").asBoolean(false)
                        && part.has("text")) {
                    answer.append(part.path("text").asText());
                }
            }

            if (answer.toString().isBlank()) {
                throw new IllegalStateException(
                        "Gemini không trả về nội dung");
            }

            return answer.toString();

        } catch (RestClientResponseException e) {

            String errorBody = e.getResponseBodyAsString();

            log.error(
                    "Gemini HTTP {} - {}",
                    e.getStatusCode().value(),
                    errorBody.replace(apiKey.trim(), "[REDACTED]")
            );

            throw e;
        }
    }
}
