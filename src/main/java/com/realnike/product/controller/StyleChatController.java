
package com.realnike.product.controller;

import com.realnike.ai.service.GeminiService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestClientResponseException;

import java.util.Map;

@RestController
public class StyleChatController {

 private static final Logger log =
         LoggerFactory.getLogger(StyleChatController.class);

 private final GeminiService geminiService;
 private final com.realnike.ai.service.CatalogAdviceService catalog;

 public StyleChatController(GeminiService geminiService, com.realnike.ai.service.CatalogAdviceService catalog) {
  this.catalog = catalog;
  this.geminiService = geminiService;
 }

 @PostMapping("/api/chat")
 public ResponseEntity<Map<String, Object>> chat(
         @RequestBody Map<String, String> body) {

  String message = body.getOrDefault("message", "");

  if (message == null || message.isBlank()
          || message.length() > 1000) {
   return ResponseEntity.badRequest().body(
           Map.of("reply",
                   "Câu hỏi phải từ 1 đến 1000 ký tự.")
   );
  }

  try {
   String prompt = """
                    Bạn là REALNIKE STYLIST,
                    trợ lý thời trang của cửa hàng RealNike.

                    Nhiệm vụ:
                    - Tư vấn phối đồ.
                    - Tư vấn lựa chọn kích thước quần áo.
                    - Gợi ý phong cách thời trang.
                    - Tư vấn trang phục theo ngân sách.
                    - Trả lời bằng tiếng Việt.
                    - Trả lời ngắn gọn, chuyên nghiệp.
                    - Không bịa đặt giá, sản phẩm hoặc tồn kho.
                    - Không yêu cầu thông tin cá nhân nhạy cảm.
                    - Nếu chưa có dữ liệu sản phẩm, hãy nói rõ.

                    Câu hỏi của khách hàng:
                    """ + message;

   String history = body.getOrDefault("history", "");
   if(history == null) history = "";
   if(history.length()>6000) history=history.substring(history.length()-6000);
   var rows = catalog.search(message);
   return ResponseEntity.ok(catalog.advice(prompt, message, rows, catalog.cards(rows), history));

  } catch (RestClientResponseException e) {

   int status = e.getStatusCode().value();

   log.error("Gemini API HTTP error: {}", status);

   String errorMessage = switch (status) {
    case 400 -> "Yêu cầu AI hoặc API key không hợp lệ.";
    case 401, 403 -> "Không thể xác thực Gemini API.";
    case 404 -> "Không tìm thấy mô hình Gemini.";
    case 429 -> "AI đã đạt giới hạn sử dụng. Vui lòng thử lại sau.";
    default -> "Máy chủ AI đang gặp sự cố.";
   };

   return ResponseEntity.status(503).body(
           Map.of("reply", errorMessage)
   );

  } catch (Exception e) {

   log.error("Gemini connection error: {}",
           e.getClass().getSimpleName());

   if (e instanceof IllegalStateException) {
    log.error("Gemini service: {}", e.getMessage());
   }

   return ResponseEntity.status(503).body(
           Map.of("reply",
                   "Trợ lý AI chưa kết nối được.")
   );
  }
 }
}
