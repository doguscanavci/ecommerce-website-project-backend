package com.bandage.ecommerce.config;

import com.bandage.ecommerce.dto.response.CategoryResponse;
import com.bandage.ecommerce.dto.response.ProductListResponse;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.boot.autoconfigure.cache.RedisCacheManagerBuilderCustomizer;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.serializer.Jackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext.SerializationPair;
import org.springframework.data.redis.serializer.StringRedisSerializer;

import java.time.Duration;
import java.util.List;

@Configuration
@EnableCaching
public class CacheConfig {

    public static final String CATEGORIES = "categories";
    public static final String PRODUCTS = "products";

    private static final Duration CATEGORIES_TTL = Duration.ofMinutes(10);
    private static final Duration PRODUCTS_TTL = Duration.ofSeconds(60);

    /**
     * Each cache stores one DTO type as typed JSON (no class names stored in Redis).
     * The cached DTOs have no date/time fields, so a plain ObjectMapper is enough.
     */
    @Bean
    public RedisCacheManagerBuilderCustomizer redisCacheCustomizer() {
        ObjectMapper objectMapper = new ObjectMapper();
        JavaType listOfCategories = objectMapper.getTypeFactory()
                .constructCollectionType(List.class, CategoryResponse.class);
        JavaType productList = objectMapper.getTypeFactory().constructType(ProductListResponse.class);

        return builder -> builder
                .withCacheConfiguration(CATEGORIES, jsonCache(objectMapper, listOfCategories, CATEGORIES_TTL))
                .withCacheConfiguration(PRODUCTS, jsonCache(objectMapper, productList, PRODUCTS_TTL));
    }

    /** Keys as plain strings under "bandage:<cache>::", values as JSON of the given type; nulls are not cached. */
    private static RedisCacheConfiguration jsonCache(ObjectMapper objectMapper, JavaType valueType, Duration ttl) {
        Jackson2JsonRedisSerializer<Object> valueSerializer = new Jackson2JsonRedisSerializer<>(objectMapper, valueType);
        return RedisCacheConfiguration.defaultCacheConfig()
                .entryTtl(ttl)
                .prefixCacheNameWith("bandage:")
                .disableCachingNullValues()
                .serializeKeysWith(SerializationPair.fromSerializer(new StringRedisSerializer()))
                .serializeValuesWith(SerializationPair.fromSerializer(valueSerializer));
    }
}
