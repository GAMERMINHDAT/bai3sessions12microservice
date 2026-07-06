package com.example.flashsale.service;

import com.example.flashsale.dto.PurchaseRequest;
import com.example.flashsale.dto.PurchaseResponse;
import com.example.flashsale.entity.Product;
import com.example.flashsale.repository.ProductRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Service
@RequiredArgsConstructor
@Slf4j
public class FlashSaleService {

    private final ProductService productService;
    private final ProductRepository productRepository;
    private final RedissonClient redissonClient;

    @Value("${flash-sale.lock.wait-time:3000}")
    private long waitTime;

    @Value("${flash-sale.lock.lease-time:10000}")
    private long leaseTime;

    /**
     * Phương thức mua hàng với Redis Distributed Lock
     * Đảm bảo chỉ một request được xử lý tại một thời điểm cho mỗi sản phẩm
     */
    public PurchaseResponse purchaseProduct(PurchaseRequest request) {
        Long productId = request.getProductId();
        Integer quantity = request.getQuantity();
        String lockKey = "lock:product:" + productId;

        log.info("🔐 Attempting to acquire lock for product: {}", productId);
        log.info("   User: {}, Quantity: {}", request.getUserId(), quantity);

        // Tạo khóa phân tán với Redisson
        RLock lock = redissonClient.getLock(lockKey);
        boolean lockAcquired = false;

        try {
            // Cố gắng giành lock với timeout
            lockAcquired = lock.tryLock(waitTime, leaseTime, TimeUnit.MILLISECONDS);

            if (!lockAcquired) {
                log.warn("⏰ Could not acquire lock for product: {}. Too many concurrent requests.", productId);
                return PurchaseResponse.builder()
                        .success(false)
                        .message("Hệ thống đang quá tải. Vui lòng thử lại sau!")
                        .productId(productId)
                        .userId(request.getUserId())
                        .build();
            }

            log.info("✅ Lock acquired successfully for product: {}", productId);

            // ===== CRITICAL SECTION: Xử lý nghiệp vụ =====
            return processPurchase(request);

        } catch (InterruptedException e) {
            log.error("❌ Interrupted while waiting for lock: {}", e.getMessage());
            Thread.currentThread().interrupt();
            return PurchaseResponse.builder()
                    .success(false)
                    .message("Hệ thống gặp lỗi. Vui lòng thử lại!")
                    .productId(productId)
                    .userId(request.getUserId())
                    .build();
        } finally {
            // LUÔN GIẢI PHÓNG LOCK trong finally block
            if (lockAcquired && lock.isHeldByCurrentThread()) {
                lock.unlock();
                log.info("🔓 Lock released for product: {}", productId);
            }
        }
    }

    /**
     * Xử lý nghiệp vụ mua hàng (CHỈ được gọi khi đã có lock)
     */
    @Transactional
    private PurchaseResponse processPurchase(PurchaseRequest request) {
        Long productId = request.getProductId();
        Integer quantity = request.getQuantity();

        try {
            // 1. Kiểm tra sản phẩm có tồn tại không
            Product product = productService.getProductById(productId);

            // 2. Kiểm tra Flash Sale đang active
            if (!productService.isFlashSaleActive(productId)) {
                return PurchaseResponse.builder()
                        .success(false)
                        .message("Sản phẩm không nằm trong chương trình Flash Sale!")
                        .productId(productId)
                        .productName(product.getName())
                        .userId(request.getUserId())
                        .build();
            }

            // 3. Kiểm tra tồn kho (Double-check)
            Integer currentStock = productService.getStock(productId);
            log.info("📦 Current stock: {}", currentStock);

            if (currentStock < quantity) {
                log.warn("❌ Insufficient stock! Available: {}, Requested: {}", currentStock, quantity);
                return PurchaseResponse.builder()
                        .success(false)
                        .message("Sản phẩm đã hết hàng! Còn " + currentStock + " sản phẩm")
                        .productId(productId)
                        .productName(product.getName())
                        .quantity(quantity)
                        .remainingStock(currentStock)
                        .userId(request.getUserId())
                        .build();
            }

            // 4. Trừ kho
            boolean deducted = productService.deductStock(productId, quantity);

            if (!deducted) {
                // Trường hợp này rất hiếm khi xảy ra vì đã check stock ở trên
                // Nhưng vẫn cần xử lý để đảm bảo an toàn
                Integer newStock = productService.getStock(productId);
                return PurchaseResponse.builder()
                        .success(false)
                        .message("Không thể trừ kho. Sản phẩm có thể đã hết. Còn " + newStock + " sản phẩm")
                        .productId(productId)
                        .productName(product.getName())
                        .remainingStock(newStock)
                        .userId(request.getUserId())
                        .build();
            }

            // 5. Tạo đơn hàng (giả lập)
            String orderId = generateOrderId(request);

            // 6. Lấy stock còn lại
            Integer remainingStock = productService.getStock(productId);

            log.info("🎉 Purchase successful!");
            log.info("   Order ID: {}", orderId);
            log.info("   Remaining stock: {}", remainingStock);

            // 7. Trả về response thành công
            return PurchaseResponse.builder()
                    .success(true)
                    .message("🎉 Mua hàng thành công!")
                    .orderId(orderId)
                    .productId(productId)
                    .productName(product.getName())
                    .quantity(quantity)
                    .remainingStock(remainingStock)
                    .purchaseTime(LocalDateTime.now())
                    .userId(request.getUserId())
                    .build();

        } catch (Exception e) {
            log.error("❌ Error processing purchase: {}", e.getMessage(), e);
            return PurchaseResponse.builder()
                    .success(false)
                    .message("Lỗi xử lý: " + e.getMessage())
                    .productId(productId)
                    .userId(request.getUserId())
                    .build();
        }
    }

    /**
     * Tạo mã đơn hàng
     */
    private String generateOrderId(PurchaseRequest request) {
        return "ORD-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase()
                + "-" + System.currentTimeMillis();
    }

    /**
     * Kiểm tra tồn kho (không cần lock - chỉ đọc)
     */
    public Integer checkStock(Long productId) {
        return productService.getStock(productId);
    }

    /**
     * Reset stock cho product (chỉ dùng để test)
     */
    @Transactional
    public Product resetStock(Long productId, Integer newStock) {
        return productService.updateStock(productId, newStock);
    }
}