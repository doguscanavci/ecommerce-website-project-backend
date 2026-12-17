package com.bandage.ecommerce.config;

import com.bandage.ecommerce.dto.response.CategoryResponse;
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

    private static final Duration CATEGORIES_TTL = Duration.ofMinutes(10);

    /**
     * "categories" holds the whole GET /categories list under one key, as typed JSON
     * (no class names stored in Redis). CategoryResponse has no date/time fields, so a plain ObjectMapper is enough.
     */
    @Bean
    public RedisCacheManagerBuilderCustomizer categoriesCacheCustomizer() {
        ObjectMapper objectMapper = new ObjectMapper();
        JavaType listOfCategories = objectMapper.getTypeFactory()
                .constructCollectionType(List.class, CategoryResponse.class);
        Jackson2JsonRedisSerializer<List<CategoryResponse>> valueSerializer =
                new Jackson2JsonRedisSerializer<>(objectMapper, listOfCategories);

        RedisCacheConfiguration categories = RedisCacheConfiguration.defaultCacheConfig()
                .entryTtl(CATEGORIES_TTL)
                .prefixCacheNameWith("bandage:")
                .disableCachingNullValues()
                .serializeKeysWith(SerializationPair.fromSerializer(new StringRedisSerializer()))
                .serializeValuesWith(SerializationPair.fromSerializer(valueSerializer));

        return builder -> builder.withCacheConfiguration(CATEGORIES, categories);
    }
}
