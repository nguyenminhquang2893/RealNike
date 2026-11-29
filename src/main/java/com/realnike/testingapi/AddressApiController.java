package com.realnike.testingapi;

import com.realnike.user.dto.AddressRequest;
import com.realnike.user.service.AddressService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.Map;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/addresses")
public class AddressApiController {

    private final AddressService addressService;

    // UC: Thêm địa chỉ nhận hàng
    @PostMapping
    public ResponseEntity<?> addAddress(@RequestBody AddressRequest request,
                                        Principal principal) {
        try {
            if (principal == null) {
                return ResponseEntity.status(401).body(Map.of(
                        "message", "Vui lòng đăng nhập để thêm địa chỉ"
                ));
            }

            addressService.addAddress(principal.getName(), request);

            return ResponseEntity.ok(Map.of(
                    "message", "Thêm địa chỉ nhận hàng thành công"
            ));

        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(Map.of(
                    "message", e.getMessage()
            ));
        }
    }

    // Lấy danh sách địa chỉ của user
    @GetMapping
    public ResponseEntity<?> getMyAddresses(Principal principal) {
        try {
            if (principal == null) {
                return ResponseEntity.status(401).body(Map.of(
                        "message", "Vui lòng đăng nhập để xem địa chỉ"
                ));
            }

            return ResponseEntity.ok(Map.of(
                    "message", "Lấy danh sách địa chỉ thành công",
                    "addresses", addressService.getMyAddresses(principal.getName())
            ));

        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(Map.of(
                    "message", e.getMessage()
            ));
        }
    }
}