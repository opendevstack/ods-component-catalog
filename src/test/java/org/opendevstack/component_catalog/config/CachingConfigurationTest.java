package org.opendevstack.component_catalog.config;

import org.ehcache.event.CacheEvent;
import org.ehcache.event.EventType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.opendevstack.component_catalog.config.ApplicationPropertiesConfiguration.BitbucketServiceCacheProps;
import org.opendevstack.component_catalog.config.ApplicationPropertiesConfiguration.ProjectsInfoServiceCacheProps;
import org.opendevstack.component_catalog.config.ApplicationPropertiesConfiguration.ProvisionedComponentsCacheProps;
import org.springframework.cache.jcache.JCacheCacheManager;
import org.springframework.cache.support.NoOpCacheManager;
import org.springframework.util.unit.DataSize;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CachingConfigurationTest {

    private CachingConfiguration config;

    @BeforeEach
    void setUp() {
        config = new CachingConfiguration();
    }

    // -------------------------------------------------------------------------
    // cacheManager — disabled branch
    // -------------------------------------------------------------------------

    @Test
    void givenCacheDisabled_whenCacheManager_thenReturnsNoOpCacheManager() {
        // given
        var catalogsCollectionCacheProps = BitbucketServiceCacheProps.builder()
                .enabled(false)
                .build();
        var projectsInfoServiceCacheProps = ProjectsInfoServiceCacheProps.builder()
                .enabled(false)
                .build();
        var projectComponentsCacheProps = ProvisionedComponentsCacheProps.builder()
                .enabled(false)
                .build();

        // when
        var cacheManager = config.cacheManager(
                catalogsCollectionCacheProps,
                projectsInfoServiceCacheProps,
                projectComponentsCacheProps
        );

        // then
        assertThat(cacheManager).isInstanceOf(NoOpCacheManager.class);
    }

    // -------------------------------------------------------------------------
    // cacheManager — enabled branch + ehCachesConfig (maxEntries branches)
    // -------------------------------------------------------------------------

    @Test
    void givenCachesEnabledWithLargeSize_whenCacheManager_thenReturnsJCacheCacheManagerExists() {
        // given
        // cacheSize = 100 MB  →  maxEntries = 100 * 1024 * 1024 / 10_000 = 10485  (> 100, uses computed value)
        var catalogsCollectionCacheProps = BitbucketServiceCacheProps.builder()
                .enabled(true)
                .maxSize(DataSize.ofMegabytes(100))
                .build();
        var projectsInfoServiceCacheProps = ProjectsInfoServiceCacheProps.builder()
                .enabled(true)
                .maxSize(DataSize.ofMegabytes(100))
                .evictionInterval(Duration.ofMinutes(120))
                .build();
        var projectComponentsCacheProps = ProvisionedComponentsCacheProps.builder()
                .enabled(true)
                .maxSize(DataSize.ofMegabytes(100))
                .build();

        // when
        var cacheManager = config.cacheManager(
                catalogsCollectionCacheProps,
                projectsInfoServiceCacheProps,
                projectComponentsCacheProps
        );

        // then
        assertThat(cacheManager).isInstanceOf(JCacheCacheManager.class);

        var nativeCacheManager = ((JCacheCacheManager) cacheManager).getCacheManager();
        try {
            assertThat(nativeCacheManager).isNotNull();
        } finally {
            nativeCacheManager.close();
        }
    }

    @Test
    void givenProjectsInfoCacheWithEvictionInterval_whenEntryExpires_thenOnlyProjectsInfoCacheExpires()
            throws InterruptedException {
        // given
        var evictionInterval = Duration.ofMillis(100);
        var bitbucketCacheProps = BitbucketServiceCacheProps.builder()
                .enabled(true)
                .maxSize(DataSize.ofMegabytes(1))
                .build();
        var projectsInfoCacheProps = ProjectsInfoServiceCacheProps.builder()
                .enabled(true)
                .maxSize(DataSize.ofMegabytes(1))
                .evictionInterval(evictionInterval)
                .build();
        var projectComponentsCacheProps = ProvisionedComponentsCacheProps.builder()
                .enabled(true)
                .maxSize(DataSize.ofMegabytes(1))
                .build();
        var cacheManager = config.cacheManager(bitbucketCacheProps, projectsInfoCacheProps, projectComponentsCacheProps);
        var nativeCacheManager = ((JCacheCacheManager) cacheManager).getCacheManager();
        var cacheNames = List.of(
                BitbucketServiceCacheProps.CACHE_NAME,
                ProjectsInfoServiceCacheProps.CACHE_NAME,
                ProvisionedComponentsCacheProps.CACHE_NAME
        );

        try {
            for (var cacheName : cacheNames) {
                var cache = cacheManager.getCache(cacheName);
                assertThat(cache).isNotNull();
                cache.put(cacheName, cacheName);
                assertThat(cache.get(cacheName, String.class)).isEqualTo(cacheName);
            }

            // when
            Thread.sleep(200);

            // then
            assertThat(cacheManager.getCache(ProjectsInfoServiceCacheProps.CACHE_NAME)
                    .get(ProjectsInfoServiceCacheProps.CACHE_NAME)).isNull();
            for (var cacheName : List.of(
                    BitbucketServiceCacheProps.CACHE_NAME,
                    ProvisionedComponentsCacheProps.CACHE_NAME
            )) {
                assertThat(cacheManager.getCache(cacheName).get(cacheName, String.class)).isEqualTo(cacheName);
            }
        } finally {
            nativeCacheManager.close();
        }
    }

    // -------------------------------------------------------------------------
    // onEvent — all relevant EventTypes
    // -------------------------------------------------------------------------

    @SuppressWarnings("unchecked")
    @ParameterizedTest
    @ValueSource(strings = {"EXPIRED", "REMOVED", "EVICTED"})
    void givenCacheEvent_whenOnEvent_thenNoException(String eventTypeName) {
        // given
        CacheEvent<Object, Object> event = mock(CacheEvent.class);
        when(event.getType()).thenReturn(EventType.valueOf(eventTypeName));
        when(event.getKey()).thenReturn("some-key");
        when(event.getOldValue()).thenReturn("old-value");
        when(event.getNewValue()).thenReturn(null);

        // when
        config.onEvent(event);

        // then: no exception is thrown
    }
}
