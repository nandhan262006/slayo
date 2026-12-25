package com.slayo.auth;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

// In-memory DB so tests never collide with a running dev server holding the
// H2 file (auth_dev.mv.db).
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:testctx;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "slayo.r2.endpoint="
})
class AuthApplicationTests {

	@Test
	void contextLoads() {
	}

}
