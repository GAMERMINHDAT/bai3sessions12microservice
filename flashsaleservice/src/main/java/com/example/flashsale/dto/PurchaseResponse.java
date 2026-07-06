package com.example.flashsale.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PurchaseResponse {
    private boolean success;
    private String message;
    private String orderId;
    private Long productId;
    private String productName;
    private Integer quantity;
    private Integer remainingStock;
    private LocalDateTime purchaseTime;
    private Long userId;
}