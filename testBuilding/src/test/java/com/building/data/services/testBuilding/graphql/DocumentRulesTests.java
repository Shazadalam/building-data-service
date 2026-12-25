package com.building.data.services.testBuilding.graphql;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Collections;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.graphql.ExecutionGraphQlResponse;
import org.springframework.graphql.ExecutionGraphQlService;
import org.springframework.graphql.support.DefaultExecutionGraphQlRequest;

@SpringBootTest
class DocumentRulesTests {

	/** Deeper than the limit, which introspection of types needs. */
	private static final String DEEP = "__schema { types { fields { type { ofType { ofType { ofType { name } } } } } } }";

	@Autowired
	private ExecutionGraphQlService graphQlService;

	private ExecutionGraphQlResponse execute(String document, Map<String, Object> variables) {
		return this.graphQlService
				.execute(new DefaultExecutionGraphQlRequest(document, null, variables, null, "test", null))
				.block();
	}

	@ParameterizedTest
	@ValueSource(strings = {
			"subscription { elements { id } }",
			"subscription($v: Boolean = true) { elements @include(if: $v) { id } }"
	})
	void subscriptionsAreRefused(String document) {
		assertThat(execute(document, Collections.singletonMap("v", null)).getErrors()).singleElement()
				.satisfies(e -> assertThat(e.getMessage()).isEqualTo("Subscriptions are not supported"));
	}

	@Test
	void aSchemaOnlyQueryIsNotLimited() {
		assertThat(execute("{ " + DEEP + " }", Map.of()).getErrors()).isEmpty();
	}

	@ParameterizedTest
	@ValueSource(strings = {
			"{ %s elements { id } }",
			"{ %s __typename }",
			"{ ...F elements { id } } fragment F on Query { %s }"
	})
	void anythingElseAtTheRootKeepsTheLimits(String document) {
		assertThat(execute(document.formatted(DEEP), Map.of()).getErrors()).isNotEmpty()
				.allSatisfy(e -> assertThat(e.getMessage()).contains("exceeds maximum allowed depth"));
	}

	@Test
	void anotherOperationThatReadsDataKeepsTheLimits() {
		assertThat(execute("query A { " + DEEP + " } query B { elements { id } }", Map.of()).getErrors())
				.isNotEmpty();
	}

	@ParameterizedTest
	@ValueSource(strings = {
			"__type(name: \"Element\") { fields(includeDeprecated: $d) { name } }",
			"__type(name: \"Category\") { enumValues(includeDeprecated: $d) { name } }"
	})
	void aNullIncludeDeprecatedIsNamed(String selection) {
		ExecutionGraphQlResponse response = execute("query($d: Boolean = false) { " + selection + " }",
				Collections.singletonMap("d", null));

		assertThat(response.getErrors()).singleElement()
				.satisfies(e -> assertThat(e.getMessage()).isEqualTo("Variable 'd' must not be null"));
	}

	@ParameterizedTest
	@ValueSource(strings = {
			"{ ... on Query { %s } }",
			"{ ...F } fragment F on Query { ...G } fragment G on Query { %s }"
	})
	void schemaFieldsInAFragmentAreNotLimited(String document) {
		assertThat(execute(document.formatted(DEEP), Map.of()).getErrors()).isEmpty();
	}

	@ParameterizedTest
	@ValueSource(strings = {
			"{ ...F } fragment F on Query { ...F }",
			"{ ...Missing }"
	})
	void brokenFragmentsAreLeftToValidation(String document) {
		assertThat(execute(document, Map.of()).getErrors()).isNotEmpty()
				.allSatisfy(e -> assertThat(e.getErrorType().toString()).isEqualTo("ValidationError"));
	}

	@ParameterizedTest
	@ValueSource(strings = {
			"{ __type(name: \"Element\") { fields(includeDeprecated: null) { name } } }",
			"{ __type(name: \"Category\") { enumValues(includeDeprecated: null) { name } } }"
	})
	void aLiteralNullIncludeDeprecatedIsNamed(String document) {
		assertThat(execute(document, Map.of()).getErrors()).singleElement()
				.satisfies(e -> assertThat(e.getMessage()).isEqualTo("Argument 'includeDeprecated' must not be null"));
	}

}
