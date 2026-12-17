package com.bandage.ecommerce.service;

import com.bandage.ecommerce.config.CacheConfig;
import com.bandage.ecommerce.dto.response.ProductListResponse;
import com.bandage.ecommerce.dto.response.ProductResponse;
import com.bandage.ecommerce.entity.Product;
import com.bandage.ecommerce.exception.ApiException;
import com.bandage.ecommerce.repository.ProductRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ProductService {

    /** Largest page size a client can request; larger limits are silently capped. */
    private static final int MAX_LIMIT = 100;

    private final ProductRepository productRepository;

    /** Page size from the "limit" query param: 25 when missing, zero or negative; at most MAX_LIMIT. */
    static int resolvePageSize(Integer limit) {
        if (limit == null || limit <= 0) {
            return 25;
        }
        return Math.min(limit, MAX_LIMIT);
    }

    /**
     * Cache key for getProducts: the normalized category, sort, page number and page size
     * (same offset rounding as getProducts), e.g. "call:sprice: ASC,id: ASC:p0:n25".
     */
    public static String cacheKey(Long categoryId, String sort, Integer limit, Integer offset) {
        int pageSize = resolvePageSize(limit);
        int pageOffset = (offset != null && offset >= 0) ? offset : 0;
        int pageNumber = pageOffset / pageSize;
        return "c" + (categoryId == null ? "all" : categoryId)
                + ":s" + buildSort(sort)
                + ":p" + pageNumber
                + ":n" + pageSize;
    }

    /**
     * Matches ShopPage.jsx / productActions.js query params:
     *   category  -> filter by category id
     *   filter    -> free-text search on product name
     *   sort      -> "price:asc" | "price:desc" | "rating:asc" | "rating:desc"
     *   limit     -> page size (default 25, at most 100)
     *   offset    -> zero-based row offset
     *
     * @Transactional(readOnly = true) keeps the Hibernate session open while
     * we map entities to DTOs below — without it, accessing the lazy
     * `images` collection on Product throws LazyInitializationException
     * once open-in-view is disabled.
     *
     * Cached (60 s, see CacheConfig) only without a name filter, keyed by the normalized
     * category / sort / page, so equivalent requests share one entry. Empty pages are not cached.
     */
    @Cacheable(cacheNames = CacheConfig.PRODUCTS,
            key = "T(com.bandage.ecommerce.service.ProductService).cacheKey(#categoryId, #sort, #limit, #offset)",
            condition = "#filterText == null || #filterText.isBlank()",
            unless = "#result.products.isEmpty()")
    @Transactional(readOnly = true)
    public ProductListResponse getProducts(Long categoryId, String filterText, String sort, Integer limit, Integer offset) {
        int pageSize = resolvePageSize(limit);
        int pageOffset = (offset != null && offset >= 0) ? offset : 0;
        int pageNumber = pageOffset / pageSize;

        Sort sortSpec = buildSort(sort);
        PageRequest pageRequest = PageRequest.of(pageNumber, pageSize, sortSpec);

        Specification<Product> spec = Specification.where(null);

        if (categoryId != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("category").get("id"), categoryId));
        }

        if (filterText != null && !filterText.isBlank()) {
            String likePattern = "%" + filterText.toLowerCase() + "%";
            spec = spec.and((root, query, cb) -> cb.like(cb.lower(root.get("name")), likePattern));
        }

        Page<Product> page = productRepository.findAll(spec, pageRequest);

        List<ProductResponse> products = page.getContent().stream()
                .map(ProductResponse::from)
                .collect(Collectors.toList());

        return new ProductListResponse(products, page.getTotalElements());
    }

    @Transactional(readOnly = true)
    public ProductResponse getProductById(Long id) {
        Product product = productRepository.findById(id)
                .orElseThrow(() -> new ApiException("Ürün bulunamadı", HttpStatus.NOT_FOUND));
        return ProductResponse.from(product);
    }

    /**
     * Sort from the "sort" query param: "price" or "rating", optionally ":asc" / ":desc" (ASC when omitted).
     * Missing, blank or unknown fields fall back to sellCount DESC ("Popularity").
     * id ASC is always the last criterion, so products with equal values keep a stable order across pages.
     */
    static Sort buildSort(String sort) {
        Sort primary;
        if (sort == null || sort.isBlank()) {
            primary = Sort.by(Sort.Direction.DESC, "sellCount");
        } else {
            String[] parts = sort.split(":");
            Sort.Direction direction = (parts.length > 1 && "desc".equalsIgnoreCase(parts[1]))
                    ? Sort.Direction.DESC : Sort.Direction.ASC;

            primary = switch (parts[0]) {
                case "price" -> Sort.by(direction, "price");
                case "rating" -> Sort.by(direction, "rating");
                default -> Sort.by(Sort.Direction.DESC, "sellCount");
            };
        }
        return primary.and(Sort.by(Sort.Direction.ASC, "id"));
    }
}