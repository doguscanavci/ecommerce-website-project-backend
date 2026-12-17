package com.bandage.ecommerce.service;

import com.bandage.ecommerce.dto.response.CategoryResponse;
import com.bandage.ecommerce.repository.CategoryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class CategoryService {

    private final CategoryRepository categoryRepository;

    /** Cached in Redis ("bandage:categories::all", 10 min TTL; see CacheConfig). */
    @Cacheable(cacheNames = "categories", key = "'all'")
    public List<CategoryResponse> getAllCategories() {
        return categoryRepository.findAll().stream()
                .map(CategoryResponse::from)
                .collect(Collectors.toList());
    }
}
