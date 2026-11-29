package com.realnike.product.controller;

import com.realnike.product.dto.SizeAdviceRequest;
import com.realnike.product.dto.SizeAdviceResponse;
import com.realnike.product.service.SizeAdviceService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
public class SizeAdviceApiController {

    private final SizeAdviceService sizeAdviceService;

    @PostMapping("/api/size-advice")
    public ResponseEntity<SizeAdviceResponse> adviseSize(
            @RequestBody SizeAdviceRequest request
    ) {
        try {
            SizeAdviceResponse response = sizeAdviceService.advise(request);
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(
                    SizeAdviceResponse.builder()
                            .success(false)
                            .message(e.getMessage())
                            .build()
            );
        }
    }
}