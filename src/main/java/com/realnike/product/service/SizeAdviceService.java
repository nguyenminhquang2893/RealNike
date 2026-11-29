package com.realnike.product.service;

import com.realnike.product.dto.SizeAdviceRequest;
import com.realnike.product.dto.SizeAdviceResponse;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.realnike.ai.service.GeminiService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class SizeAdviceService {

    private static final Logger log = LoggerFactory.getLogger(SizeAdviceService.class);
    private final GeminiService geminiService;

    public SizeAdviceService(GeminiService geminiService) {
        this.geminiService = geminiService;
    }

    private final ObjectMapper objectMapper = new ObjectMapper();

    private record SizeRule(
            String group,
            String size,
            int minWeight,
            int maxWeight,
            Integer minHeight,
            Integer maxHeight
    ) {}

    public SizeAdviceResponse advise(SizeAdviceRequest request) {
        validateRequest(request);

        String baseSize = calculateBaseSize(request);
        if (request.getAvailableSizes() != null && !request.getAvailableSizes().isEmpty()) {
            final String expected = baseSize;
            boolean inStock = request.getAvailableSizes().stream()
                    .filter(java.util.Objects::nonNull)
                    .anyMatch(v -> expected.equalsIgnoreCase(safe(v.getSizeName()))
                            && v.getStock() != null && v.getStock() > 0
                            && (safe(request.getSelectedColor()).isEmpty()
                            || safe(request.getSelectedColor()).equalsIgnoreCase(safe(v.getColorName()))));
            if (!inStock) {
                return SizeAdviceResponse.builder().success(true)
                        .recommendedSize(baseSize)
                        .reason(buildDefaultReason(request, baseSize))
                        .message("Size phù hợp chưa được xác nhận còn hàng cho màu đã chọn. Không nên chọn size khác chỉ vì còn hàng.")
                        .build();
            }
        }

        try {
            String outputText = geminiService.ask(buildPrompt(request, baseSize));

            SizeAdviceResponse aiResponse = parseAiResponse(outputText);

            aiResponse.setSuccess(true);

            /*
             * Chốt size bằng backend rule.
             * Không cho AI tự đổi size.
             */
            aiResponse.setRecommendedSize(baseSize);
            if (aiResponse.getReason() == null || aiResponse.getReason().isBlank()) {
                aiResponse.setReason(buildDefaultReason(request, baseSize));
            }

            return aiResponse;

        } catch (Exception e) {
            log.warn("Gemini size advice failed: {}", e.getClass().getSimpleName());
            return fallbackResponse(request, baseSize);
        }
    }

    private void validateRequest(SizeAdviceRequest request) {
        if (request == null) {
            throw new RuntimeException("Thiếu dữ liệu tư vấn size.");
        }

        if (request.getCustomerHeight() == null || request.getCustomerHeight() < 100 || request.getCustomerHeight() > 230) {
            throw new RuntimeException("Chiều cao phải từ 100 đến 230 cm.");
        }

        if (request.getCustomerWeight() == null || request.getCustomerWeight() < 30 || request.getCustomerWeight() > 250) {
            throw new RuntimeException("Cân nặng phải từ 30 đến 250 kg.");
        }
    }

    private List<SizeRule> getSizeRules() {
        return List.of(
                new SizeRule("NAM_AO", "S", 50, 58, 160, 165),
                new SizeRule("NAM_AO", "M", 59, 68, 166, 172),
                new SizeRule("NAM_AO", "L", 69, 76, 173, 178),
                new SizeRule("NAM_AO", "XL", 77, 85, 179, 185),
                new SizeRule("NAM_AO", "2XL", 86, 95, 185, 190),

                new SizeRule("NAM_QUAN", "29", 50, 58, null, null),
                new SizeRule("NAM_QUAN", "30", 59, 65, null, null),
                new SizeRule("NAM_QUAN", "31", 66, 72, null, null),
                new SizeRule("NAM_QUAN", "32", 73, 80, null, null),
                new SizeRule("NAM_QUAN", "33", 81, 88, null, null),
                new SizeRule("NAM_QUAN", "34", 89, 95, null, null),

                new SizeRule("NU_AO", "S", 40, 47, 150, 155),
                new SizeRule("NU_AO", "M", 48, 54, 156, 160),
                new SizeRule("NU_AO", "L", 55, 59, 161, 165),
                new SizeRule("NU_AO", "XL", 60, 65, 166, 170),

                new SizeRule("NU_QUAN", "26/S", 40, 45, null, null),
                new SizeRule("NU_QUAN", "27/M", 46, 50, null, null),
                new SizeRule("NU_QUAN", "28/L", 51, 55, null, null),
                new SizeRule("NU_QUAN", "29/XL", 56, 60, null, null),
                new SizeRule("NU_QUAN", "30/2XL", 61, 65, null, null)
        );
    }

    private String calculateBaseSize(SizeAdviceRequest request) {
        String group = resolveSizeGroup(request);
        int weight = request.getCustomerWeight();

        return getSizeRules().stream()
                .filter(rule -> rule.group().equals(group))
                .filter(rule -> weight >= rule.minWeight() && weight <= rule.maxWeight())
                .map(SizeRule::size)
                .findFirst()
                .orElseGet(() -> findNearestSizeByWeight(group, weight));
    }

    private String findNearestSizeByWeight(String group, int weight) {
        List<SizeRule> rules = getSizeRules().stream()
                .filter(rule -> rule.group().equals(group))
                .toList();

        if (rules.isEmpty()) {
            return "M";
        }

        if (weight < rules.get(0).minWeight()) {
            return rules.get(0).size();
        }

        return rules.get(rules.size() - 1).size();
    }

    private String resolveSizeGroup(SizeAdviceRequest request) {
        boolean female = isFemale(request);
        boolean pants = isPantsProduct(request);

        if (female && pants) return "NU_QUAN";
        if (female) return "NU_AO";
        if (pants) return "NAM_QUAN";

        return "NAM_AO";
    }

    private boolean isFemale(SizeAdviceRequest request) {
        String customerGender = safe(request.getCustomerGender());
        String productGender = safe(request.getProductGender());

        return customerGender.equalsIgnoreCase("NU")
                || customerGender.equalsIgnoreCase("NỮ")
                || customerGender.equalsIgnoreCase("FEMALE")
                || productGender.equalsIgnoreCase("NU")
                || productGender.equalsIgnoreCase("NỮ")
                || productGender.equalsIgnoreCase("FEMALE");
    }

    private boolean isPantsProduct(SizeAdviceRequest request) {
        String productName = safe(request.getProductName()).toLowerCase();

        return productName.contains("quần")
                || productName.contains("quan")
                || productName.contains("pants")
                || productName.contains("jean")
                || productName.contains("short");
    }

    private String buildPrompt(SizeAdviceRequest request, String baseSize) {
        return """
                Bạn là trợ lý tư vấn size quần áo cho website thời trang Việt Nam.

                Size đề xuất đã được hệ thống backend tính theo bảng size chuẩn:
                recommendedSize: %s

                Nhiệm vụ của bạn:
                - KHÔNG được thay đổi recommendedSize.
                - KHÔNG được tự tính lại size.
                - Chỉ viết lý do ngắn gọn, dễ hiểu cho khách hàng.
                - Size được tính chủ yếu theo cân nặng; chiều cao và form chỉ là thông tin tham khảo. Không khẳng định chắc chắn vừa người.
                - Không được nói sai khoảng cân nặng trong bảng size.
                - Không khẳng định tồn kho hoặc độ vừa vặn. Nhắc khách đối chiếu số đo thực tế.
                - Trả lời DUY NHẤT bằng JSON hợp lệ.
                - Không markdown, không giải thích ngoài JSON.

                Bảng size chuẩn của shop:
                %s

                Thông tin sản phẩm:
                productName: %s
                brand: %s
                material: %s
                productGender: %s

                Thông tin khách:
                customerHeight: %s cm
                customerWeight: %s kg
                customerGender: %s
                fitPreference: %s

                JSON format:
                {
                  "recommendedSize": "%s",
                  "reason": "Lý do ngắn gọn bằng tiếng Việt, tối đa 3 câu."
                }
                """.formatted(
                baseSize,
                buildSizeGuideText(),
                safe(request.getProductName()),
                safe(request.getBrand()),
                safe(request.getMaterial()),
                safe(request.getProductGender()),
                request.getCustomerHeight(),
                request.getCustomerWeight(),
                safe(request.getCustomerGender()),
                safe(request.getFitPreference()),
                baseSize
        );
    }

    private String buildSizeGuideText() {
        StringBuilder builder = new StringBuilder();

        builder.append("NAM - ÁO:\n");
        appendRules(builder, "NAM_AO", true);

        builder.append("\nNAM - QUẦN:\n");
        appendRules(builder, "NAM_QUAN", false);

        builder.append("\nNỮ - ÁO:\n");
        appendRules(builder, "NU_AO", true);

        builder.append("\nNỮ - QUẦN:\n");
        appendRules(builder, "NU_QUAN", false);

        return builder.toString();
    }

    private void appendRules(StringBuilder builder, String group, boolean includeHeight) {
        getSizeRules().stream()
                .filter(rule -> rule.group().equals(group))
                .forEach(rule -> {
                    builder.append(rule.size())
                            .append(": ")
                            .append(rule.minWeight())
                            .append("-")
                            .append(rule.maxWeight())
                            .append("kg");

                    if (includeHeight && rule.minHeight() != null && rule.maxHeight() != null) {
                        builder.append(", ")
                                .append(rule.minHeight())
                                .append("-")
                                .append(rule.maxHeight())
                                .append("cm");
                    }

                    builder.append("\n");
                });
    }

    private SizeAdviceResponse parseAiResponse(String outputText) {
        try {
            if (outputText == null || outputText.isBlank()) {
                throw new RuntimeException("Gemini không trả về kết quả.");
            }

            String json = extractJson(outputText);
            JsonNode node = objectMapper.readTree(json);

            String recommendedSize = node.path("recommendedSize").asText(null);
            String reason = node.path("reason").asText(null);

            if (recommendedSize == null || recommendedSize.isBlank()) {
                throw new RuntimeException("AI không trả về size hợp lệ.");
            }

            return SizeAdviceResponse.builder()
                    .success(true)
                    .recommendedSize(recommendedSize)
                    .reason(reason)
                    .build();

        } catch (Exception e) {
            throw new RuntimeException("Không đọc được kết quả tư vấn size từ AI.");
        }
    }

    private SizeAdviceResponse fallbackResponse(SizeAdviceRequest request, String baseSize) {
        return SizeAdviceResponse.builder()
                .success(true)
                .recommendedSize(baseSize)
                .reason(buildDefaultReason(request, baseSize))
                .message("Dùng tư vấn dự phòng vì AI tạm thời không phản hồi.")
                .build();
    }

    private String buildDefaultReason(SizeAdviceRequest request, String baseSize) {
        return "Theo bảng size tham khảo dựa chủ yếu trên cân nặng; chiều cao đã nhập là "
                + request.getCustomerHeight()
                + "cm và cân nặng "
                + request.getCustomerWeight()
                + "kg, hệ thống gợi ý size "
                + baseSize
                + ". Hãy đối chiếu số đo thực tế và size còn hàng trước khi mua.";
    }

    private String extractJson(String text) {
        String cleaned = text.trim();

        if (cleaned.startsWith("```")) {
            cleaned = cleaned
                    .replaceFirst("^```json", "")
                    .replaceFirst("^```", "")
                    .replaceFirst("```$", "")
                    .trim();
        }

        int start = cleaned.indexOf("{");
        int end = cleaned.lastIndexOf("}");

        if (start >= 0 && end > start) {
            return cleaned.substring(start, end + 1);
        }

        return cleaned;
    }

    private String safe(String value) {
        return value == null ? "" : value.trim();
    }
}
