package com.bandage.ecommerce.config;

import org.springframework.cache.annotation.CachingConfigurer;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.context.annotation.Configuration;

/**
 * Keeps the API up when the cache is not: cache errors are logged instead of failing the request.
 * Kept apart from CacheConfig: this class has no dependencies and only overrides the error handler,
 * so the caching infrastructure does not force other beans to initialize early.
 */
@Configuration
public class CacheErrorConfig implements CachingConfigurer {

    @Override
    public CacheErrorHandler errorHandler() {
        return new LoggingCacheErrorHandler();
    }
}
