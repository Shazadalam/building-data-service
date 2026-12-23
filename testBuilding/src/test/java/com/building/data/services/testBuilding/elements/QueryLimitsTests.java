package com.building.data.services.testBuilding.elements;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.graphql.ExecutionGraphQlService;
import org.springframework.graphql.test.tester.ExecutionGraphQlServiceTester;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class QueryLimitsTests {

	@Autowired
	ExecutionGraphQlService graphQlService;

	@Test
	void queryAtDepthSixIsAllowed() {
		ExecutionGraphQlServiceTester.create(graphQlService)
				.document("{ element(id: \"wall-L1-001\") { hosted { host { hosted { host { id } } } } } }")
				.execute()
				.path("element.hosted[0].host.hosted[0].host.id")
				.entity(String.class)
				.isEqualTo("wall-L1-001");
	}

	@Test
	void queryAtDepthSevenIsRejected() {
		ExecutionGraphQlServiceTester.create(graphQlService)
				.document("{ element(id: \"wall-L1-001\") { hosted { host { hosted { host { hosted { id } } } } } } }")
				.execute()
				.errors()
				.satisfy(errors -> assertThat(errors).singleElement()
						.satisfies(e -> assertThat(e.getMessage()).contains("maximum query depth exceeded 7 > 6")));
	}

}
