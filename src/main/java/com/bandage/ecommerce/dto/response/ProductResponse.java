package com.bandage.ecommerce.dto.response;

import com.bandage.ecommerce.entity.Product;
import com.bandage.ecommerce.entity.ProductImage;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ProductResponse {
    private Long id;
    private String name;
    private String description;
    private BigDecimal price;
    private Integer stock;
    private Double rating;
    private Integer sell_count;
    private Long category_id;
    private Long store_id;
    private List<ProductImageResponse> images;

    /** Images in "index" order (images without an index last); the entity collection has no defined order. */
    private static final Comparator<ProductImage> IMAGE_ORDER =
            Comparator.comparing(ProductImage::getIndex, Comparator.nullsLast(Comparator.naturalOrder()));

    public static ProductResponse from(Product p) {
        List<ProductImageResponse> imgs = p.getImages() == null ? List.of() :
                p.getImages().stream()
                        .sorted(IMAGE_ORDER)
                        .map(ProductImageResponse::from)
                        .collect(Collectors.toList());

        return new ProductResponse(
                p.getId(),
                p.getName(),
                p.getDescription(),
                p.getPrice(),
                p.getStock(),
                p.getRating(),
                p.getSellCount(),
                p.getCategory() != null ? p.getCategory().getId() : null,
                p.getStore() != null ? p.getStore().getId() : null,
                imgs
        );
    }
}
