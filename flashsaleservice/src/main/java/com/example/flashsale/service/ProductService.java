package com.example.flashsale.service;

import com.example.flashsale.entity.Product;
import com.example.flashsale.repository.ProductRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
public class ProductService {

    private final ProductRepository productRepository;

    @Transactional
    public Product createProduct(Product product) {
        return productRepository.save(product);
    }

    public Product getProductById(Long id) {
        return productRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Product not found with id: " + id));
    }

    @Transactional
    public boolean deductStock(Long productId, Integer quantity) {
        int updatedRows = productRepository.deductStock(productId, quantity);
        if (updatedRows > 0) {
            log.info("✅ Stock deducted successfully. Product: {}, Quantity: {}", productId, quantity);
            return true;
        } else {
            log.warn("❌ Failed to deduct stock. Insufficient stock for product: {}", productId);
            return false;
        }
    }

    public Integer getStock(Long productId) {
        return productRepository.getStock(productId);
    }

    @Transactional
    public Product updateStock(Long productId, Integer newStock) {
        Product product = getProductById(productId);
        product.setStock(newStock);
        return productRepository.save(product);
    }

    @Transactional
    public Product initializeProductForFlashSale(Long productId, Integer stock) {
        Product product = getProductById(productId);
        product.setStock(stock);
        product.setFlashSaleActive(true);
        return productRepository.save(product);
    }

    public boolean isFlashSaleActive(Long productId) {
        Product product = getProductById(productId);
        return product.getFlashSaleActive() != null && product.getFlashSaleActive();
    }
}