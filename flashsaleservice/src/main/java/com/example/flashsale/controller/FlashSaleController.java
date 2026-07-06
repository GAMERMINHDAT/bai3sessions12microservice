package com.example.flashsale.controller;

import com.example.flashsale.dto.PurchaseRequest;
import com.example.flashsale.dto.PurchaseResponse;
import com.example.flashsale.entity.Product;
import com.example.flashsale.service.FlashSaleService;
import com.example.flashsale.service.ProductService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/flash-sale")
@RequiredArgsConstructor
@Slf4j
public class FlashSaleController {

    private final FlashSaleService flashSaleService;
    private final ProductService productService;

    /**
     * API mua hàng Flash Sale
     */
    @PostMapping("/purchase")
    public ResponseEntity<PurchaseResponse> purchase(@Valid @RequestBody PurchaseRequest request) {
        log.info("📥 Flash sale purchase request: {}", request);
        PurchaseResponse response = flashSaleService.purchaseProduct(request);

        if (response.isSuccess()) {
            return ResponseEntity.ok(response);
        } else {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
        }
    }

    /**
     * API kiểm tra tồn kho
     */
    @GetMapping("/stock/{productId}")
    public ResponseEntity<Integer> checkStock(@PathVariable Long productId) {
        Integer stock = flashSaleService.checkStock(productId);
        return ResponseEntity.ok(stock);
    }

    /**
     * API khởi tạo sản phẩm cho Flash Sale
     */
    @PostMapping("/products")
    public ResponseEntity<Product> createProduct(@RequestBody Product product) {
        Product savedProduct = productService.createProduct(product);
        return ResponseEntity.status(HttpStatus.CREATED).body(savedProduct);
    }

    /**
     * API kích hoạt Flash Sale cho sản phẩm
     */
    @PostMapping("/products/{productId}/activate")
    public ResponseEntity<Product> activateFlashSale(
            @PathVariable Long productId,
            @RequestParam Integer stock) {
        Product product = productService.initializeProductForFlashSale(productId, stock);
        return ResponseEntity.ok(product);
    }

    /**
     * API reset stock (chỉ dùng để test)
     */
    @PutMapping("/products/{productId}/reset-stock")
    public ResponseEntity<Product> resetStock(
            @PathVariable Long productId,
            @RequestParam Integer newStock) {
        Product product = flashSaleService.resetStock(productId, newStock);
        return ResponseEntity.ok(product);
    }
}