package com.bandage.ecommerce.dto;

import com.bandage.ecommerce.dto.response.ProductImageResponse;
import com.bandage.ecommerce.dto.response.ProductResponse;
import com.bandage.ecommerce.entity.Product;
import com.bandage.ecommerce.entity.ProductImage;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static com.bandage.ecommerce.support.TestFixtures.product;
import static org.assertj.core.api.Assertions.assertThat;

class ProductResponseTest {

    @Test
    void imagesAreOrderedByIndexWithMissingIndexLast() {
        Product product = product(1L, "10.00", 5);
        product.setImages(new ArrayList<>(List.of(
                image(product, "c.jpg", 2),
                image(product, "none.jpg", null),
                image(product, "a.jpg", 0),
                image(product, "b.jpg", 1))));

        ProductResponse response = ProductResponse.from(product);

        assertThat(response.getImages())
                .extracting(ProductImageResponse::getUrl)
                .containsExactly("a.jpg", "b.jpg", "c.jpg", "none.jpg");
    }

    private static ProductImage image(Product product, String url, Integer index) {
        return ProductImage.builder().url(url).index(index).product(product).build();
    }
}
