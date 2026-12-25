package com.building.data.services.testBuilding.graphql;

import java.util.stream.Collectors;
import java.util.stream.IntStream;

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
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;

@SpringBootTest
class AliasLengthLimitTests {

	private static final String LONGEST = "x".repeat(128);

	private static final String TOO_LONG = "x".repeat(129);

	@Autowired
	ExecutionGraphQlService graphQlService;

	@MockitoSpyBean
	ElementRepository repository;

	@Test
	void anAliasOfTheMaximumLengthIsAllowed() {
		var response = execute("{ elements { " + LONGEST + ": name } }");

		assertThat(response.getErrors()).isEmpty();
		assertThat(response.getData().toString()).contains(LONGEST);
	}

	@ParameterizedTest
	@ValueSource(strings = { "{ %s: elements { id } }", "{ elements { %s: name } }",
			"{ elements { host { properties { %s: name } } } }", "{ elements { ... on Element { %s: name } } }",
			"{ elements { ...F } } fragment F on Element { properties { %s: name } }",
			"{ __schema { types { %s: name } } }" })
	void aLongerAliasIsRejectedWhereverItIsWritten(String query) {
		var response = execute(query.formatted(TOO_LONG));

		assertThat(response.getErrors()).singleElement()
				.satisfies(e -> assertThat(e.getMessage()).contains("alias longer than 128 characters"));
		assertThat((Object) response.getData()).isNull();
		verifyNoInteractions(this.repository);
	}

	/** The shapes that repeat one alias most: a fragment used over and over, within 99 fields. */
	@ParameterizedTest
	@ValueSource(strings = { "{ elements { properties { %1$s } } } fragment F on Property { %2$s: name }",
			"{ elements { %3$s } } fragment F on Property { %2$s: name }",
			"{ %4$s } fragment F on Element { %2$s: name }" })
	void fragmentsWithTheLongestAliasStayUnderFiveMegabytes(String shape) {
		String spreads = "...F ".repeat(97);
		String lists = repeat(49, "p%d: properties { ...F }");
		String roots = repeat(49, "r%d: elements { ...F }");

		var response = execute(shape.formatted(spreads, LONGEST, lists, roots));

		assertThat(response.getErrors()).isEmpty();
		assertThat(JsonMapper.builder().build().writeValueAsBytes(response.getData()).length)
				.isLessThan(5_000_000);
	}

	/** The largest response found: two fragments of long aliases, one of them used twice. */
	@Test
	void theLargestKnownResponseStaysUnderFiveMegabytes() {
		String aliases = IntStream.range(0, 48)
				.mapToObj(i -> ("a" + i + LONGEST).substring(0, 128) + ": name")
				.collect(Collectors.joining(" "));

		var response = execute("{ elements { p: properties { ...F ...G } q: properties { ...F } } } "
				+ "fragment F on Property { " + aliases + " } fragment G on Property { " + LONGEST + ": name }");

		assertThat(response.getErrors()).isEmpty();
		assertThat(JsonMapper.builder().build().writeValueAsBytes(response.toMap()).length)
				.isBetween(4_000_000, 5_000_000);
	}

	@Test
	void aLongAliasInAnOperationThatIsNotRunIsRejected() {
		var request = new DefaultExecutionGraphQlRequest(
				"query A { elements { id } } query B { elements { " + TOO_LONG + ": id } }", "A", null, null, "test",
				null);

		assertThat(this.graphQlService.execute(request).block().getErrors()).singleElement()
				.satisfies(e -> assertThat(e.getMessage()).contains("alias longer than 128 characters"));
		verifyNoInteractions(this.repository);
	}

	private static String repeat(int count, String text) {
		return IntStream.range(0, count).mapToObj(text::formatted).collect(Collectors.joining(" "));
	}

	private ExecutionGraphQlResponse execute(String query) {
		return this.graphQlService
				.execute(new DefaultExecutionGraphQlRequest(query, null, null, null, "test", null))
				.block();
	}

}
