package com.building.data.services.testBuilding.graphql;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import graphql.ErrorType;
import graphql.GraphQLError;
import graphql.GraphqlErrorBuilder;
import graphql.language.SourceLocation;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class ErrorTextsTests {

	private static final String UNKNOWN = "'ROOF' is not a category. Use WALL, DOOR, WINDOW or ROOM.";

	private static final String NO_VALUE = "Variable 'i' has an invalid value: "
			+ "Variable 'i' has coerced Null value for NonNull type 'ID!'";

	@ParameterizedTest
	@ValueSource(strings = {
			"Validation error (WrongType@[elements]) : argument 'category' with value 'EnumValue{name='ROOF'}' "
					+ "is not a valid 'Category' - Literal value not in allowable values",
			"Validation error (BadValueForDefaultArg) : Bad default value 'EnumValue{name='ROOF'}' "
					+ "for type 'Category'",
			"Validation error (WrongType@[elements]) : argument 'category' with value 'EnumValue{name='ROOF'}' "
					+ "is not a valid 'Category'",
			"Variable 'c' has an invalid value: Invalid input for enum 'Category'. No value found for name 'ROOF'" })
	void namesACategoryThatDoesNotExist(String message) {
		assertThat(ErrorTexts.text(message, Map.of())).isEqualTo(UNKNOWN);
	}

	@Test
	void asksForNoQuotes() {
		String message = "Validation error (WrongType@[elements]) : argument 'category' with value "
				+ "'StringValue{value='WALL'}' is not a valid 'Category' - Expected an AST type of 'EnumValue'";

		assertThat(ErrorTexts.text(message, Map.of()))
				.isEqualTo("Write the category without quotes: WALL, DOOR, WINDOW or ROOM.");
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', quoteCharacter = '`', textBlock = """
			Bad default value 'StringValue{value='WALL'}' for type 'Category' | Write the category without quotes: WALL, DOOR, WINDOW or ROOM.
			value 'IntValue{value=3}' is not a valid 'Category'               | '3' is not a category. Use WALL, DOOR, WINDOW or ROOM.
			but it was a 'Integer'                                            | but it was a 'number'
			but it was a 'LinkedHashMap'                                      | but it was a 'object'
			""")
	void rewordsQuotedDefaultsNumbersAndJavaTypes(String message, String expected) {
		assertThat(ErrorTexts.text(message, Map.of())).isEqualTo(expected);
	}

	@Test
	void rewordingKeepsEverythingButTheMessage() {
		GraphQLError error = GraphqlErrorBuilder.newError()
				.message("%s", "but it was a 'Integer' 100%")
				.location(new SourceLocation(1, 7))
				.path(List.of("elements"))
				.errorType(ErrorType.ValidationError)
				.extensions(Map.of("key", "value"))
				.build();

		GraphQLError reworded = ErrorTexts.reworded(error, Map.of());

		assertThat(reworded.getMessage()).isEqualTo("but it was a 'number' 100%");
		assertThat(reworded).usingRecursiveComparison().ignoringFields("message").isEqualTo(error);
	}

	@Test
	void tellsAVariableLeftOutFromOneSentAsNull() {
		Map<String, Object> sent = new HashMap<>();
		sent.put("i", null);

		assertThat(ErrorTexts.text(NO_VALUE, Map.of())).isEqualTo("Variable 'i' was not provided");
		assertThat(ErrorTexts.text(NO_VALUE, sent)).isEqualTo(NO_VALUE);
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', quoteCharacter = '`', textBlock = """
			value 'IntValue{value=3}' is not a valid 'ID'                   | value '3' is not a valid 'ID'
			value 'EnumValue{name='X'}' is not a valid 'ID'                 | value 'X' is not a valid 'ID'
			value 'NullValue{}' is not a valid 'ID'                         | value 'null' is not a valid 'ID'
			value 'ArrayValue{values=[IntValue{value=1}]}' is not valid     | value '[...]' is not valid
			value 'ObjectValue{objectFields=[ObjectField{name='a'}]}' is no | value '{...}' is no
			but it was a 'StringValue'                                      | but it was a 'string'
			""")
	void takesClassNamesOutOfMessages(String message, String expected) {
		assertThat(ErrorTexts.text(message, Map.of())).isEqualTo(expected);
	}

}
