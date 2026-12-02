package org.opendevstack.component_catalog.config;

import org.junit.jupiter.api.Test;
import org.opendevstack.component_catalog.config.ApplicationPropertiesConfiguration.BitbucketServiceCacheProps;
import org.opendevstack.component_catalog.server.services.CacheWarmupService;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.context.ConfigurationPropertiesAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.cache.CacheManager;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.config.ScheduledTaskHolder;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class CacheSchedulingIntegrationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ConfigurationPropertiesAutoConfiguration.class))
            .withUserConfiguration(
                    ApplicationPropertiesConfiguration.class,
                    CacheScheduling.class,
                    SchedulingTestConfiguration.class
            )
            .withBean(CacheManager.class, () -> mock(CacheManager.class))
            .withBean(CacheWarmupService.class, () -> mock(CacheWarmupService.class));

    @Test
    void givenEvictionInterval_whenSpringContextStarts_thenIntervalIsBoundAndScheduleIsRegistered() {
        contextRunner
                .withPropertyValues(
                        "component-catalog.caching.bitbucket-service-cache.enabled=true",
                        "component-catalog.caching.bitbucket-service-cache.eviction-interval=15m"
                )
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(CacheScheduling.class);
                    assertThat(context.getBean(BitbucketServiceCacheProps.class).getEvictionInterval())
                            .isEqualTo(Duration.ofMinutes(15));
                    assertThat(context.getBean(ScheduledTaskHolder.class).getScheduledTasks()).hasSize(1);
                });
    }

    @Configuration
    @EnableScheduling
    static class SchedulingTestConfiguration {
    }
}
