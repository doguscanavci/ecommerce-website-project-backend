package com.bandage.ecommerce.cache;

import com.bandage.ecommerce.PostgresContainerConfig;
import com.bandage.ecommerce.dto.response.CategoryResponse;
import com.bandage.ecommerce.dto.response.ProductListResponse;
import com.bandage.ecommerce.entity.Category;
import com.bandage.ecommerce.entity.Product;
import com.bandage.ecommerce.repository.CategoryRepository;
import com.bandage.ecommerce.repository.ProductRepository;
import com.bandage.ecommerce.service.CategoryService;
import com.bandage.ecommerce.service.ProductService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.net.ServerSocket;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * With the Redis cache configured but Redis unreachable, reads still succeed from the database:
 * LoggingCacheErrorHandler turns every cache error into a miss. Test data as in OrderConcurrencyIntegrationTest.
 */
@SpringBootTest
@ActiveProfiles("test")
@Import(PostgresContainerConfig.class)
class CacheFailSafeIntegrationTest {

    /** A port nothing listens on: found free, then closed again. */
    private static final int CLOSED_PORT = findClosedPort();

    @DynamicPropertySource
    static void unreachableRedis(DynamicPropertyRegistry registry) {
        // spring.data.redis.url (from application.properties) wins over host/port, so the URL is overridden.
        registry.add("spring.data.redis.url", () -> "redis://localhost:" + CLOSED_PORT);
        registry.add("spring.cache.type", () -> "redis");
    }

    @Autowired private ProductService productService;
    @Autowired private CategoryService categoryService;
    @Autowired private JdbcTemplate jdbcTemplate;
    @SpyBean private ProductRepository productRepository;
    @SpyBean private CategoryRepository categoryRepository;

    private Long categoryId;
    private Long productId;

    @BeforeEach
    void createTestData() {
        String suffix = UUID.randomUUID().toString();

        Category category = categoryRepository.save(Category.builder()
                .title("Fail-safe " + suffix).img("test.png").gender("e")
                .build());
        categoryId = category.getId();

        productId = productRepository.save(Product.builder()
                .name("Fail-safe product " + suffix)
                .price(new BigDecimal("10.00"))
                .stock(3)
                .category(category)
                .build()).getId();

        clearInvocations(productRepository, categoryRepository);
    }

    @AfterEach
    void deleteTestData() {
        jdbcTemplate.update("DELETE FROM products WHERE id = ?", productId);
        jdbcTemplate.update("DELETE FROM categories WHERE id = ?", categoryId);
    }

    @Test
    void productsAreServedFromTheDatabaseWhenRedisIsDown() {
        ProductListResponse first = productService.getProducts(categoryId, null, null, 25, 0);
        ProductListResponse second = productService.getProducts(categoryId, null, null, 25, 0);

        verify(productRepository, times(2)).findAll(any(Specification.class), any(Pageable.class));
        assertThat(List.of(first, second)).allSatisfy(page -> {
            assertThat(page.getTotal()).isEqualTo(1L);
            assertThat(page.getProducts()).extracting(p -> p.getId()).containsExactly(productId);
        });
    }

    @Test
    void categoriesAreServedFromTheDatabaseWhenRedisIsDown() {
        List<CategoryResponse> first = categoryService.getAllCategories();
        List<CategoryResponse> second = categoryService.getAllCategories();

        verify(categoryRepository, times(2)).findAll();
        assertThat(first).extracting(CategoryResponse::getId).contains(categoryId);
        assertThat(second).extracting(CategoryResponse::getId).contains(categoryId);
    }

    private static int findClosedPort() {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
