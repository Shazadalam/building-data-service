package com.building.data.services.testBuilding;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class VersionControllerTests {

	@Test
	void versionEndpointReturnsAppVersion(@Autowired MockMvc mvc) throws Exception {
		mvc.perform(get("/version"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.name").value("testBuilding"))
				.andExpect(jsonPath("$.version").value("0.0.1-SNAPSHOT"));
	}

}
