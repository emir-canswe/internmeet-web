package com.internmeet.web;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/** Uygulama gerçek PostgreSQL ile ayağa kalkar; Flyway şeması ile JPA varlıkları uyumludur. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class InternmeetWebApplicationIT {

	@Test
	void contextLoads() {
	}

}
