package com.libhub.gateway;

import org.junit.jupiter.api.Test;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import com.libhub.gateway.security.TestSecurityKeys;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class LibraryApiGatewayApplicationTests {

    // Context tests không đọc khóa thật hoặc .env ngoài máy lập trình viên.
    @DynamicPropertySource
    static void registerSecurityProperties(DynamicPropertyRegistry registry) {
        TestSecurityKeys.register(registry);
    }


	@Test
	void contextLoads() {
	}

}
