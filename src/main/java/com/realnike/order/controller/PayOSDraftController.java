package com.realnike.order.controller;
import com.realnike.order.dto.CheckoutRequest;
import com.realnike.order.service.PayOSDraftService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import java.security.Principal;
import java.util.Map;
@RestController @RequiredArgsConstructor
@RequestMapping("/api/payment/payos/checkout")
public class PayOSDraftController {
 private final PayOSDraftService service;
 private ResponseEntity<?> ok(Object value){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(value==null?Map.of("state","NONE"):value);}
 @GetMapping("/active") public ResponseEntity<?> active(Principal p){return p==null?ResponseEntity.status(401).build():ok(service.active(p.getName()));}
 @PostMapping("/prepare") public ResponseEntity<?> prepare(Principal p,@RequestHeader("X-RN-Checkout") String marker,@ModelAttribute CheckoutRequest request){
  if(p==null)return ResponseEntity.status(401).build();
  try{Long code=service.begin(p.getName(),request);return ok(service.prepare(code,p.getName()));}
  catch(RuntimeException e){return ResponseEntity.badRequest().body(Map.of("message","Không thể tạo QR. Kiểm tra giỏ hàng, voucher, địa chỉ hoặc giao dịch đang chờ."));}
 }
 @GetMapping("/{code}") public ResponseEntity<?> status(Principal p,@PathVariable Long code){if(p==null)return ResponseEntity.status(401).build();try{return ok(service.status(code,p.getName()));}catch(RuntimeException e){return ResponseEntity.notFound().build();}}
 @PostMapping("/{code}/cancel") public ResponseEntity<?> cancel(Principal p,@RequestHeader("X-RN-Checkout") String marker,@PathVariable Long code){if(p==null)return ResponseEntity.status(401).build();try{return ok(service.cancel(code,p.getName()));}catch(RuntimeException e){return ResponseEntity.status(409).body(Map.of("message","Chưa xác nhận hủy từ PayOS. Không tạo giao dịch mới."));}}
}
