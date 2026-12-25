package com.building.data.services.testBuilding.graphql;

import java.util.Collections;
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

	@Test
	void namesTheVariableThatIsNull() {
		ExecutionGraphQlResponse response = execute("query($showIds: Boolean = true) { elements { id @include(if: $showIds) } }",
				null, Collections.singletonMap("showIds", null));

		assertThat(response.getErrors()).singleElement()
				.satisfies(e -> assertThat(e.getMessage()).isEqualTo("Variable 'showIds' must not be null"));
	}

	@Test
	void aVariableDeclaredRequiredKeepsItsError() {
		ExecutionGraphQlResponse response = execute("query($v: Boolean!) { elements { id @include(if: $v) } }");

		assertThat(response.getErrors()).singleElement()
				.satisfies(e -> assertThat(e.getMessage()).contains("for NonNull type 'Boolean!'"));
	}

	@Test
	void aVariableThatIsLeftOutUsesItsDefault() {
		ExecutionGraphQlResponse response = execute("query($v: Boolean = true) { elements { id @include(if: $v) } }",
				null, Map.of());

		assertThat(response.getErrors()).isEmpty();
		assertThat(response.getData().toString()).contains("wall-L1-001");
	}

	/** Both operations declare the variable, so checking the one that is not run would show. */
	@Test
	void onlyTheOperationThatRunsIsChecked() {
		ExecutionGraphQlResponse response = execute("query A($v: String) { elements(level: $v) { id } } "
				+ "query B($v: Boolean = true) { elements { id @include(if: $v) } }", "A",
				Collections.singletonMap("v", null));

		assertThat(response.getErrors()).isEmpty();
	}

	private ExecutionGraphQlResponse execute(String query) {
		return execute(query, null, Collections.singletonMap("v", null));
	}

	private ExecutionGraphQlResponse execute(String query, String operationName, Map<String, Object> variables) {
		return this.graphQlService
				.execute(new DefaultExecutionGraphQlRequest(query, operationName, variables, null, "test", null))
				.block();
	}

}
