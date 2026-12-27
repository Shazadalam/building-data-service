package com.building.data.services.testBuilding.graphql;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import com.building.data.services.testBuilding.elements.Category;
import graphql.GraphQLError;
import graphql.GraphqlErrorBuilder;
import reactor.core.publisher.Mono;

import org.springframework.graphql.server.WebGraphQlInterceptor;
import org.springframework.graphql.server.WebGraphQlRequest;
import org.springframework.graphql.server.WebGraphQlResponse;
import org.springframework.stereotype.Component;

/**
 * Rewords the graphql-java messages about a wrong category and a variable that was left
 * out, and takes the Java class names out of the values that messages quote. Only the text
 * of a message changes.
 */
@Component
class ErrorTexts implements WebGraphQlInterceptor {

	private static final List<String> NAMES = Arrays.stream(Category.values()).map(Category::name).toList();

	/** "WALL, DOOR, WINDOW or ROOM". */
	private static final String CATEGORIES = NAMES.stream().limit(NAMES.size() - 1L).collect(Collectors.joining(", "))
			+ " or " + NAMES.getLast();

	private static final Pattern QUOTED = Pattern
			.compile("(?s).*value 'StringValue\\{value='.*'\\}' (?:is not a valid|for type) 'Category'.*");

	private static final List<Pattern> UNKNOWN = List.of(
			Pattern.compile("(?s).*value '(?:Enum|Int|Float|Boolean)Value\\{(?:name|value)='?([\\w.+-]+)'?\\}' "
					+ "(?:is not a valid|for type) 'Category'.*"),
			Pattern.compile("(?s)Variable '\\w+' has an invalid value: Invalid input for enum 'Category'\\. "
					+ "No value found for name '(.*)'"));

	private static final Pattern NO_VALUE = Pattern.compile("Variable '(\\w+)' has an invalid value: "
			+ "Variable '\\1' has coerced Null value for NonNull type '.*'");

	/** A scalar value as graphql-java prints it, for example {@code IntValue{value=3}}. */
	private static final Pattern VALUE = Pattern
			.compile("(?:Enum|String|Int|Float|Boolean)Value\\{(?:name|value)=('?)(.*?)\\1\\}");

	/** A list or object, which graphql-java quotes with all its nodes. */
	private static final Pattern COMPOSITE = Pattern.compile("(?s)'(Array|Object)Value\\{.*\\}'");

	/** The name of a node class, as in "Expected an AST type of 'StringValue'". */
	private static final Pattern NODE = Pattern.compile("'(Enum|String|Int|Float|Boolean|Array|Object)Value'");

	/** The Java class of a variable's value, as in "but it was a 'LinkedHashMap'". */
	private static final Pattern JAVA_TYPE = Pattern
			.compile("but it was a '(Integer|Long|BigInteger|Double|BigDecimal|Boolean|LinkedHashMap|ArrayList)'");

	private static final Map<String, String> JSON_TYPES = Map.of("Integer", "number", "Long", "number",
			"BigInteger", "number", "Double", "number", "BigDecimal", "number", "Boolean", "boolean",
			"LinkedHashMap", "object", "ArrayList", "array");

	@Override
	public Mono<WebGraphQlResponse> intercept(WebGraphQlRequest request, Chain chain) {
		return chain.next(request).map(response -> {
			List<GraphQLError> errors = response.getExecutionResult().getErrors();
			if (errors.isEmpty()) {
				return response;
			}
			Map<String, Object> variables = request.getVariables();
			return response.transform(result -> result
					.errors(errors.stream().map(error -> reworded(error, variables)).toList()));
		});
	}

	static GraphQLError reworded(GraphQLError error, Map<String, Object> variables) {
		String message = text(error.getMessage(), variables);
		if (message.equals(error.getMessage())) {
			return error;
		}
		// The message goes in as an argument, so a % in it is not read as a format.
		return GraphqlErrorBuilder.newError()
				.message("%s", message)
				.locations(error.getLocations())
				.path(error.getPath())
				.errorType(error.getErrorType())
				.extensions(error.getExtensions())
				.build();
	}

	static String text(String message, Map<String, Object> variables) {
		if (QUOTED.matcher(message).matches()) {
			return "Write the category without quotes: " + CATEGORIES + ".";
		}
		for (Pattern pattern : UNKNOWN) {
			Matcher unknown = pattern.matcher(message);
			if (unknown.matches()) {
				return "'" + unknown.group(1) + "' is not a category. Use " + CATEGORIES + ".";
			}
		}
		Matcher noValue = NO_VALUE.matcher(message);
		if (noValue.matches() && !variables.containsKey(noValue.group(1))) {
			return "Variable '" + noValue.group(1) + "' was not provided";
		}
		return withoutClassNames(message);
	}

	private static String withoutClassNames(String message) {
		String text = COMPOSITE.matcher(message)
				.replaceAll(found -> found.group(1).equals("Array") ? "'[...]'" : "'{...}'");
		text = VALUE.matcher(text).replaceAll("$2").replace("NullValue{}", "null");
		text = NODE.matcher(text).replaceAll(found -> "'" + found.group(1).toLowerCase(Locale.ROOT) + "'");
		return JAVA_TYPE.matcher(text)
				.replaceAll(found -> "but it was a '" + JSON_TYPES.get(found.group(1)) + "'");
	}

}
