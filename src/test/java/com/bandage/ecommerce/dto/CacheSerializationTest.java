package com.bandage.ecommerce.dto;

import com.bandage.ecommerce.dto.response.CategoryResponse;
import com.bandage.ecommerce.dto.response.ProductImageResponse;
import com.bandage.ecommerce.dto.response.ProductListResponse;
import com.bandage.ecommerce.dto.response.ProductResponse;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.serializer.Jackson2JsonRedisSerializer;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

/** The Redis value serializers as CacheConfig builds them: typed JSON, no Redis needed. */
class CacheSerializationTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    private Jackson2JsonRedisSerializer<Object> serializerFor(JavaType type) {
        return new Jackson2JsonRedisSerializer<>(objectMapper, type);
    }

    @Test
    void productListRoundTripsAsTypedJson() {
        ProductListResponse original = new ProductListResponse(List.of(
                new ProductResponse(1L, "Gömlek", "Pamuklu", new BigDecimal("49.99"), 12, 4.5, 30, 3L, 7L,
                        List.of(new ProductImageResponse("https://img/1a.jpg", 0),
                                new ProductImageResponse("https://img/1b.jpg", 1))),
                new ProductResponse(2L, "Etek", "Kısa", new BigDecimal("120.00"), 0, 3.0, 5, 4L, 8L, List.of())),
                436L);
        Jackson2JsonRedisSerializer<Object> serializer =
                serializerFor(objectMapper.getTypeFactory().constructType(ProductListResponse.class));

        byte[] bytes = serializer.serialize(original);
        ProductListResponse copy = (ProductListResponse) serializer.deserialize(bytes);

        assertThat(new String(bytes, StandardCharsets.UTF_8)).doesNotContain("@class", "com.bandage");
        assertThat(copy.getTotal()).isEqualTo(436L);
        assertThat(copy.getProducts()).hasSize(2);
        for (int i = 0; i < 2; i++) {
            ProductResponse expected = original.getProducts().get(i);
            ProductResponse actual = copy.getProducts().get(i);
            assertThat(actual.getId()).isEqualTo(expected.getId());
            assertThat(actual.getName()).isEqualTo(expected.getName());
            assertThat(actual.getPrice()).isEqualByComparingTo(expected.getPrice());
            assertThat(actual.getStock()).isEqualTo(expected.getStock());
            assertThat(actual.getRating()).isEqualTo(expected.getRating());
            assertThat(actual.getSell_count()).isEqualTo(expected.getSell_count());
            assertThat(actual.getCategory_id()).isEqualTo(expected.getCategory_id());
            assertThat(actual.getStore_id()).isEqualTo(expected.getStore_id());
            assertThat(actual.getImages())
                    .extracting(ProductImageResponse::getUrl, ProductImageResponse::getIndex)
                    .containsExactlyElementsOf(expected.getImages().stream()
                            .map(img -> tuple(img.getUrl(), img.getIndex()))
                            .toList());
        }
        assertThat(copy.getProducts().get(0).getPrice()).isEqualByComparingTo("49.99");
    }

    @Test
    void categoryListRoundTripsAsTypedJson() {
        List<CategoryResponse> original = List.of(
                new CategoryResponse(1L, "Tişört", "https://img/k1.jpg", "k", 4.2, "k:tisort"),
                new CategoryResponse(2L, "Ayakkabı", "https://img/e2.jpg", "e", 3.9, "e:ayakkabi"));
        Jackson2JsonRedisSerializer<Object> serializer = serializerFor(
                objectMapper.getTypeFactory().constructCollectionType(List.class, CategoryResponse.class));

        byte[] bytes = serializer.serialize(original);
        @SuppressWarnings("unchecked")
        List<CategoryResponse> copy = (List<CategoryResponse>) serializer.deserialize(bytes);

        assertThat(new String(bytes, StandardCharsets.UTF_8)).doesNotContain("@class", "com.bandage");
        assertThat(copy)
                .extracting(CategoryResponse::getId, CategoryResponse::getTitle, CategoryResponse::getImg,
                        CategoryResponse::getGender, CategoryResponse::getRating, CategoryResponse::getCode)
                .containsExactly(
                        tuple(1L, "Tişört", "https://img/k1.jpg", "k", 4.2, "k:tisort"),
                        tuple(2L, "Ayakkabı", "https://img/e2.jpg", "e", 3.9, "e:ayakkabi"));
    }
}
