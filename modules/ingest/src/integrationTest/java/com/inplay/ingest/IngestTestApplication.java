package com.inplay.ingest;

import org.springframework.boot.autoconfigure.SpringBootApplication;

/** ingest 는 라이브러리 모듈이라 @DataMongoTest 가 찾을 부트 설정이 없다. 통합 테스트 전용. */
@SpringBootApplication
class IngestTestApplication {}
