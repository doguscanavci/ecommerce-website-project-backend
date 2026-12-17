package com.bandage.ecommerce.cache;

import com.bandage.ecommerce.PostgresContainerConfig;
import com.bandage.ecommerce.dto.response.CategoryResponse;
import com.bandage.ecommerce.dto.response.ProductListResponse;
import com.bandage.ecommerce.entity.Category;
import com.bandage.ecommerce.entity.Product;
import com.bandage.ecommerce.entity.ProductImage;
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
import org.springframework.cache.CacheManager;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * The Redis cache with a real Redis: repeated reads hit the database once, filtered and empty
 * results are not cached. Each test creates its own category and product (committed, no test
 * transaction) and deletes them afterwards, like OrderConcurrencyIntegrationTest.
 */
@SpringBootTest
@ActiveProfiles("test")
@Import(PostgresContainerConfig.class)
@Testcontainers
class CacheBehaviorIntegrationTest {

    private static final long MISSING_CATEGORY_ID = 999_999L;

    @Container
    static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);

    /**
     * application.properties sets spring.data.redis.url, which wins over host/port, so the URL is
     * overridden. spring.cache.type=redis replaces the test profile's "none".
     */
    @DynamicPropertySource
    static void redisProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.redis.url",
                () -> "redis://" + REDIS.getHost() + ":" + REDIS.getMappedPort(6379));
        registry.add("spring.cache.type", () -> "redis");
    }

    @Autowired private ProductService productService;
    @Autowired private CategoryService categoryService;
    @Autowired private CacheManager cacheManager;
    @Autowired private StringRedisTemplate redisTemplate;
    @Autowired private JdbcTemplate jdbcTemplate;
    @SpyBean private ProductRepository productRepository;
    @SpyBean private CategoryRepository categoryRepository;

    private Long categoryId;
    private Long productId;

    @BeforeEach
    void createTestData() {
        String suffix = UUID.randomUUID().toString();

        Category category = categoryRepository.save(Category.builder()
                .title("Cache " + suffix).img("test.png").gender("k")
                .build());
        categoryId = category.getId();

        Product product = Product.builder()
                .name("Cache product " + suffix)
                .price(new BigDecimal("49.99"))
                .stock(5)
                .category(category)
                .build();
        product.getImages().add(ProductImage.builder().url("test.jpg").index(0).product(product).build());
        productId = productRepository.save(product).getId();

        cacheManager.getCacheNames().forEach(name -> cacheManager.getCache(name).clear());
        clearInvocations(productRepository, categoryRepository);
    }

    @AfterEach
    void deleteTestData() {
        jdbcTemplate.update("DELETE FROM product_images WHERE product_id = ?", productId);
        jdbcTemplate.update("DELETE FROM products WHERE id = ?", productId);
        jdbcTemplate.update("DELETE FROM categories WHERE id = ?", categoryId);
    }

    @Test
    void sameProductPageIsReadFromTheDatabaseOnce() {
        ProductListResponse first = productService.getProducts(categoryId, null, null, 25, 0);
        ProductListResponse second = productService.getProducts(categoryId, null, null, 25, 0);
        // offset 24 is still page 0 with 25 per page: same key
        ProductListResponse third = productService.getProducts(categoryId, null, null, 25, 24);

        verifyProductQueries(1);
        assertThat(first.getTotal()).isEqualTo(1L);
        assertThat(List.of(first, second, third))
                .allSatisfy(page -> assertThat(page.getProducts())
                        .extracting(p -> p.getId())
                        .containsExactly(productId));
        assertThat(second.getProducts().get(0).getPrice()).isEqualByComparingTo("49.99");
    }

    @Test
    void nameFilteredRequestsAreNotCached() {
        productService.getProducts(categoryId, "a", null, 25, 0);
        productService.getProducts(categoryId, "a", null, 25, 0);

        verifyProductQueries(2);
    }

    @Test
    void emptyResultsAreNotCached() {
        ProductListResponse result = productService.getProducts(MISSING_CATEGORY_ID, null, null, 25, 0);
        productService.getProducts(MISSING_CATEGORY_ID, null, null, 25, 0);

        verifyProductQueries(2);
        assertThat(result.getProducts()).isEmpty();
        assertThat(redisTemplate.hasKey(productsKey(MISSING_CATEGORY_ID))).isFalse();
    }

    @Test
    void categoriesAreReadFromTheDatabaseOnce() {
        List<CategoryResponse> first = categoryService.getAllCategories();
        List<CategoryResponse> second = categoryService.getAllCategories();

        verify(categoryRepository, times(1)).findAll();
        assertThat(second).extracting(CategoryResponse::getId).contains(categoryId);
        assertThat(second).extracting(CategoryResponse::getId)
                .containsExactlyElementsOf(first.stream().map(CategoryResponse::getId).toList());
    }

    @Test
    void productPageIsStoredUnderItsPrefixedKey() {
        productService.getProducts(categoryId, null, null, 25, 0);

        assertThat(redisTemplate.hasKey(productsKey(categoryId))).isTrue();
    }

    private static String productsKey(Long categoryId) {
        return "bandage:products::" + ProductService.cacheKey(categoryId, null, 25, 0);
    }

    private void verifyProductQueries(int expected) {
        verify(productRepository, times(expected))
                .findAll(any(Specification.class), any(Pageable.class));
    }
}
