package com.bandage.ecommerce.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.Cache;
import org.springframework.cache.interceptor.CacheErrorHandler;

/**
 * Cache failures (e.g. Redis down or timing out) are logged and swallowed: a failed get acts as a
 * cache miss and the method reads the database, a failed put/evict/clear is skipped.
 * One warning line per failure, without a stack trace, so an outage does not flood the log.
 */
@Slf4j
public class LoggingCacheErrorHandler implements CacheErrorHandler {

    @Override
    public void handleCacheGetError(RuntimeException exception, Cache cache, Object key) {
        warn("get", cache, key, exception);
    }

    @Override
    public void handleCachePutError(RuntimeException exception, Cache cache, Object key, Object value) {
        warn("put", cache, key, exception);
    }

    @Override
    public void handleCacheEvictError(RuntimeException exception, Cache cache, Object key) {
        warn("evict", cache, key, exception);
    }

    @Override
    public void handleCacheClearError(RuntimeException exception, Cache cache) {
        warn("clear", cache, null, exception);
    }

    private static void warn(String operation, Cache cache, Object key, RuntimeException exception) {
        log.warn("Cache {} failed (cache={}, key={}): {}: {}",
                operation, cache.getName(), key, exception.getClass().getName(), exception.getMessage());
    }
}
