package com.realnike.tryon.controller;

import com.realnike.tryon.dto.TryOnResponse;
import com.realnike.tryon.service.VirtualTryOnService;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

@RestController
@RequestMapping("/api/try-on")
@RequiredArgsConstructor
public class VirtualTryOnController {

    private final VirtualTryOnService virtualTryOnService;

    @GetMapping("/history")
    public ResponseEntity<?> getHistory(
            @RequestParam Long productId,
            HttpSession session
    ) {
        return ResponseEntity.ok(
                virtualTryOnService.getHistory(productId, session.getId())
        );
    }

    @PostMapping
    public ResponseEntity<?> createTryOn(
            @RequestParam Long productId,
            @RequestParam Long variantId,
            @RequestParam("personImage") MultipartFile personImage,
            HttpSession session
    ) {
        try {
        TryOnResponse response = virtualTryOnService.createTryOn(
                productId,
                variantId,
                personImage,
                session.getId()
        );
        return ResponseEntity.ok(response);
        } catch (IllegalArgumentException e) { return ResponseEntity.badRequest().body(Map.of("message", e.getMessage())); }
    }


    @GetMapping("/{id}")
    public ResponseEntity<?> getTryOn(@PathVariable Long id, HttpSession session) {
        try {
            return ResponseEntity.ok(virtualTryOnService.getTryOn(id, session.getId()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }
}
