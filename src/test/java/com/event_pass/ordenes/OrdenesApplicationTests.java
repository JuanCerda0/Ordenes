package com.event_pass.ordenes;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
class OrdenesApplicationTests {

	@Autowired
	private com.event_pass.ordenes.repository.OrdenRepository ordenRepository;

	@Test
	void contextLoads() {
		org.junit.jupiter.api.Assertions.assertNotNull(ordenRepository);
	}

}
