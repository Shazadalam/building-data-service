package com.building.data.services.testBuilding.graphql;

import java.util.HashMap;
import java.util.Map;

import com.building.data.services.testBuilding.elements.ElementRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.graphql.ExecutionGraphQlResponse;
import org.springframework.graphql.ExecutionGraphQlService;
import org.springframework.graphql.support.DefaultExecutionGraphQlRequest;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;

@SpringBootTest
class NullVariableCheckTests {

	@Autowired
	ExecutionGraphQlService graphQlService;

	@MockitoSpyBean
	ElementRepository repository;

	@ParameterizedTest
	@ValueSource(strings = { "query($v: Boolean = true) { elements @include(if: $v) { id } }",
			"query($v: Boolean = true) { ... @include(if: $v) { elements { id } } }",
			"query($v: Boolean = true) { ... on Query { elements { id @skip(if: $v) } } }",
			"query($v: Boolean = true) { elements { ...F @include(if: $v) } } fragment F on Element { id }",
			"query($v: Boolean = true) { elements { host { ...F } } } "
					+ "fragment F on Element { properties { name @include(if: $v) } }",
			"query($v: ID = \"wall-L1-001\") { element(id: $v) { id } }",
			"query($v: String = \"Element\") { __schema { queryType { name } } __type(name: $v) { name } }" })
	void rejectsANullWhereverAValueIsRequired(String query) {
		ExecutionGraphQlResponse response = execute(query);

		assertThat(response.getErrors()).singleElement()
				.satisfies(e -> assertThat(e.getMessage()).isEqualTo("Variable 'v' must not be null"));
		assertThat((Object) response.getData()).isNull();
		verifyNoInteractions(this.repository);
	}

	@Test
	void rejectsAVariableUsedBothWhereNullIsAllowedAndWhereItIsNot() {
		ExecutionGraphQlResponse response = execute(
				"query($v: String = \"Element\") { elements(level: $v) { id } __type(name: $v) { name } }");

		assertThat(response.getErrors()).singleElement()
				.satisfies(e -> assertThat(e.getMessage()).isEqualTo("Variable 'v' must not be null"));
		verifyNoInteractions(this.repository);
	}

	@Test
	void allowsANullWhereNullIsAllowed() {
		assertThat(execute("query($v: String) { elements(level: $v) { id } }").getErrors()).isEmpty();
	}

	private ExecutionGraphQlResponse execute(String query) {
		Map<String, Object> variables = new HashMap<>();
		variables.put("v", null);
		return this.graphQlService
				.execute(new DefaultExecutionGraphQlRequest(query, null, variables, null, "test", null))
				.block();
	}

}
