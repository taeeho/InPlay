package com.inplay.api;

import java.util.concurrent.TimeUnit;
import org.springframework.boot.autoconfigure.mongo.MongoClientSettingsBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.mongodb.repository.config.EnableMongoRepositories;

/**
 * 레포지토리는 com.inplay.ingest 에 있어 Boot 기본 스캔(com.inplay.api) 범위 밖이라 명시한다.
 * {@link InPlayApplication} 에 두면 @WebMvcTest 슬라이스까지 끌려와 mongoTemplate 없이 실패한다.
 */
@Configuration
@EnableMongoRepositories(basePackages = "com.inplay.ingest")
public class PersistenceConfig {

    /** 기본 30초면 DB 가 내려갔을 때 화면과 health 가 그만큼 멈춘다. */
    @Bean
    MongoClientSettingsBuilderCustomizer failFastWhenMongoIsDown() {
        return settings -> settings.applyToClusterSettings(
                cluster -> cluster.serverSelectionTimeout(3, TimeUnit.SECONDS));
    }
}
