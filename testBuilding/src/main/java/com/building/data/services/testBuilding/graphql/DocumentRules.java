package com.building.data.services.testBuilding.graphql;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import graphql.execution.AbortExecutionException;
import graphql.execution.instrumentation.InstrumentationContext;
import graphql.execution.instrumentation.InstrumentationState;
import graphql.execution.instrumentation.SimplePerformantInstrumentation;
import graphql.execution.instrumentation.parameters.InstrumentationValidationParameters;
import graphql.language.Field;
import graphql.language.FragmentDefinition;
import graphql.language.FragmentSpread;
import graphql.language.InlineFragment;
import graphql.language.OperationDefinition;
import graphql.language.SelectionSet;
import graphql.validation.QueryComplexityLimits;
import graphql.validation.ValidationError;

import org.springframework.stereotype.Component;

/**
 * Rules applied to a whole document before it is validated.
 * <p>
 * Subscriptions are refused here: the schema has none, and graphql-java fails with a server
 * error while validating some of them.
 * <p>
 * A document that only reads the schema is let past the depth and width limits, which the
 * query that GraphQL tools send would exceed. graphql-java's own introspection checks and
 * the request size limit still apply.
 */
@Component
class DocumentRules extends SimplePerformantInstrumentation {

	@Override
	public InstrumentationContext<List<ValidationError>> beginValidation(
			InstrumentationValidationParameters parameters, InstrumentationState state) {
		List<OperationDefinition> operations = parameters.getDocument()
				.getDefinitionsOfType(OperationDefinition.class);
		if (operations.stream().anyMatch(o -> o.getOperation() == OperationDefinition.Operation.SUBSCRIPTION)) {
			throw new AbortExecutionException("Subscriptions are not supported");
		}
		Map<String, FragmentDefinition> fragments = parameters.getDocument()
				.getDefinitionsOfType(FragmentDefinition.class)
				.stream()
				.collect(Collectors.toMap(FragmentDefinition::getName, Function.identity(), (first, second) -> first));
		if (!operations.isEmpty() && operations.stream()
				.allMatch(o -> readsOnlyTheSchema(o.getSelectionSet(), fragments, new HashSet<>()))) {
			parameters.getGraphQLContext().put(QueryComplexityLimits.KEY, QueryComplexityLimits.NONE);
		}
		return super.beginValidation(parameters, state);
	}

	/**
	 * Looks through fragments at the root. This runs before validation, so a fragment may be
	 * missing or refer to itself; each is visited once.
	 */
	private static boolean readsOnlyTheSchema(SelectionSet selections, Map<String, FragmentDefinition> fragments,
			Set<String> visited) {
		return selections.getSelections().stream().allMatch(selection -> {
			if (selection instanceof Field field) {
				return field.getName().equals("__schema") || field.getName().equals("__type");
			}
			if (selection instanceof InlineFragment inline) {
				return readsOnlyTheSchema(inline.getSelectionSet(), fragments, visited);
			}
			FragmentDefinition fragment = fragments.get(((FragmentSpread) selection).getName());
			return fragment != null && (!visited.add(fragment.getName())
					|| readsOnlyTheSchema(fragment.getSelectionSet(), fragments, visited));
		});
	}

}
