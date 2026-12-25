package com.building.data.services.testBuilding.graphql;

import graphql.ExecutionResult;
import graphql.execution.AbortExecutionException;
import graphql.execution.instrumentation.InstrumentationContext;
import graphql.execution.instrumentation.InstrumentationState;
import graphql.execution.instrumentation.SimplePerformantInstrumentation;
import graphql.execution.instrumentation.parameters.InstrumentationExecuteOperationParameters;
import graphql.language.Field;
import graphql.language.Node;
import org.springframework.stereotype.Component;

/**
 * Rejects a query with an alias over {@link #MAX_LENGTH} characters. The response repeats
 * an alias for every element, and for every use of the fragment it is written in, so the
 * request size limit alone does not bound the response.
 * <p>
 * Only the query text is walked, without expanding fragments: an alias is as long wherever
 * it ends up.
 */
@Component
class AliasLengthLimit extends SimplePerformantInstrumentation {

	static final int MAX_LENGTH = 128;

	@Override
	public InstrumentationContext<ExecutionResult> beginExecuteOperation(
			InstrumentationExecuteOperationParameters parameters, InstrumentationState state) {
		check(parameters.getExecutionContext().getDocument());
		return super.beginExecuteOperation(parameters, state);
	}

	private static void check(Node<?> node) {
		if (node instanceof Field field && field.getAlias() != null && field.getAlias().length() > MAX_LENGTH) {
			throw new AbortExecutionException("Query has an alias longer than " + MAX_LENGTH + " characters");
		}
		node.getChildren().forEach(AliasLengthLimit::check);
	}

}
