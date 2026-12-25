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
						.satisfies(e -> assertThat(e.getMessage()).contains("Query depth 7 exceeds maximum allowed depth 6")));
	}

	@Test
	void aFragmentIsMeasuredAtEveryPlaceItIsUsed() {
		assertRejected("{ elements { ...F hosted { host { hosted { host { ...F } } } } } } "
				+ "fragment F on Element { host { hosted { id } } }", "Query depth 8 exceeds maximum allowed depth 6");
	}

	@Test
	void queryOfOneHundredFieldsIsAllowed() {
		ExecutionGraphQlServiceTester.create(graphQlService)
				.document("{ elements { " + "id ".repeat(99) + "} }")
				.execute()
				.errors()
				.verify();
	}

	@Test
	void queryOfOneHundredAndOneFieldsIsRejected() {
		assertRejected("{ elements { " + "id ".repeat(100) + "} }",
				"Query has 101 fields which exceeds maximum allowed 100");
	}

	@Test
	void eachOperationIsCountedOnItsOwn() {
		String sixty = "{ elements { " + "id ".repeat(59) + "} }";

		ExecutionGraphQlServiceTester.create(graphQlService)
				.document("query A " + sixty + " query B " + sixty)
				.operationName("A")
				.execute()
				.errors()
				.verify();
	}

	@Test
	void fragmentsInsideFragmentsCountAtEveryUse() {
		// elements, then four uses of G, each four uses of the seven fields in H: 1 + 4 * 4 * 7.
		assertRejected("{ elements { ...G ...G ...G ...G } } fragment G on Element { ...H ...H ...H ...H } "
				+ "fragment H on Element { id name level id name level id }",
				"fields which exceeds maximum allowed 100");
	}

	@Test
	void introspectionFieldsCount() {
		assertRejected("{ __schema { types { " + "name ".repeat(97) + "} } elements { id } }",
				"Query has 101 fields which exceeds maximum allowed 100");
	}

	private void assertRejected(String query, String message) {
		ExecutionGraphQlServiceTester.create(graphQlService)
				.document(query)
				.execute()
				.errors()
				.satisfy(errors -> assertThat(errors).singleElement()
						.satisfies(e -> assertThat(e.getMessage()).contains(message)));
	}

}
