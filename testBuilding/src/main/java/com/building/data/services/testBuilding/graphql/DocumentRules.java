package com.building.data.services.testBuilding.graphql;

import java.util.List;

import graphql.execution.AbortExecutionException;
import graphql.execution.instrumentation.InstrumentationContext;
import graphql.execution.instrumentation.InstrumentationState;
import graphql.execution.instrumentation.SimplePerformantInstrumentation;
import graphql.execution.instrumentation.parameters.InstrumentationValidationParameters;
import graphql.language.Field;
import graphql.language.OperationDefinition;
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
		if (!operations.isEmpty() && operations.stream().allMatch(DocumentRules::readsOnlyTheSchema)) {
			parameters.getGraphQLContext().put(QueryComplexityLimits.KEY, QueryComplexityLimits.NONE);
		}
		return super.beginValidation(parameters, state);
	}

	/** A fragment at the root does not count, so such a query keeps the limits. */
	private static boolean readsOnlyTheSchema(OperationDefinition operation) {
		return operation.getSelectionSet().getSelections().stream()
				.allMatch(selection -> selection instanceof Field field
						&& (field.getName().equals("__schema") || field.getName().equals("__type")));
	}

}
