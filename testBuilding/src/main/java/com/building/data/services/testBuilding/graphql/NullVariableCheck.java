package com.building.data.services.testBuilding.graphql;

import java.util.List;

import graphql.execution.AbortExecutionException;
import graphql.execution.ExecutionContext;
import graphql.execution.instrumentation.InstrumentationState;
import graphql.execution.instrumentation.SimplePerformantInstrumentation;
import graphql.execution.instrumentation.parameters.InstrumentationExecutionParameters;
import graphql.introspection.Introspection;
import graphql.language.Argument;
import graphql.language.Directive;
import graphql.language.Field;
import graphql.language.FragmentDefinition;
import graphql.language.FragmentSpread;
import graphql.language.InlineFragment;
import graphql.language.NullValue;
import graphql.language.OperationDefinition;
import graphql.language.Selection;
import graphql.language.SelectionSet;
import graphql.language.VariableReference;
import graphql.schema.GraphQLArgument;
import graphql.schema.GraphQLCompositeType;
import graphql.schema.GraphQLFieldDefinition;
import graphql.schema.GraphQLTypeUtil;
import org.springframework.stereotype.Component;

/**
 * Rejects a {@code null} variable used where the schema requires a value. GraphQL allows
 * a nullable variable there when it has a default, and graphql-java then fails with a
 * server error if the request sends {@code null}.
 * <p>
 * Walks the operation that is about to run, before any field is collected or fetched.
 */
@Component
class NullVariableCheck extends SimplePerformantInstrumentation {

	@Override
	public ExecutionContext instrumentExecutionContext(ExecutionContext context,
			InstrumentationExecutionParameters parameters, InstrumentationState state) {
		OperationDefinition operation = context.getOperationDefinition();
		checkDirectives(context, operation.getDirectives());
		checkSelections(context, operation.getSelectionSet(), context.getGraphQLSchema().getQueryType());
		return context;
	}

	private void checkSelections(ExecutionContext context, SelectionSet selections, GraphQLCompositeType parent) {
		for (Selection<?> selection : selections.getSelections()) {
			if (selection instanceof Field field) {
				checkField(context, field, parent);
			}
			else if (selection instanceof InlineFragment fragment) {
				checkDirectives(context, fragment.getDirectives());
				GraphQLCompositeType type = fragment.getTypeCondition() == null ? parent
						: type(context, fragment.getTypeCondition().getName());
				checkSelections(context, fragment.getSelectionSet(), type);
			}
			else if (selection instanceof FragmentSpread spread) {
				checkDirectives(context, spread.getDirectives());
				FragmentDefinition fragment = context.getFragmentsByName().get(spread.getName());
				checkDirectives(context, fragment.getDirectives());
				checkSelections(context, fragment.getSelectionSet(),
						type(context, fragment.getTypeCondition().getName()));
			}
		}
	}

	private void checkField(ExecutionContext context, Field field, GraphQLCompositeType parent) {
		checkDirectives(context, field.getDirectives());
		GraphQLFieldDefinition definition = Introspection.getFieldDef(context.getGraphQLSchema(), parent,
				field.getName());
		for (Argument argument : field.getArguments()) {
			check(context, argument, definition.getArgument(argument.getName()));
		}
		if (field.getSelectionSet() != null) {
			checkSelections(context, field.getSelectionSet(),
					(GraphQLCompositeType) GraphQLTypeUtil.unwrapAll(definition.getType()));
		}
	}

	private void checkDirectives(ExecutionContext context, List<Directive> directives) {
		for (Directive directive : directives) {
			for (Argument argument : directive.getArguments()) {
				check(context, argument,
						context.getGraphQLSchema().getDirective(directive.getName()).getArgument(argument.getName()));
			}
		}
	}

	private void check(ExecutionContext context, Argument argument, GraphQLArgument definition) {
		// Validation refuses a literal null for a required argument, so this is includeDeprecated.
		if (argument.getValue() instanceof NullValue && requiresValue(definition)) {
			throw new AbortExecutionException("Argument '" + argument.getName() + "' must not be null");
		}
		if (argument.getValue() instanceof VariableReference variable
				&& requiresValue(definition) && sentNull(context, variable.getName())) {
			throw new AbortExecutionException("Variable '" + variable.getName() + "' must not be null");
		}
	}

	/**
	 * graphql-java declares introspection's includeDeprecated as optional, yet fails on null.
	 */
	private boolean requiresValue(GraphQLArgument definition) {
		return GraphQLTypeUtil.isNonNull(definition.getType()) || definition.getName().equals("includeDeprecated");
	}

	/** True only for a null value; a variable that was left out has no entry. */
	private boolean sentNull(ExecutionContext context, String name) {
		return context.getCoercedVariables().containsKey(name) && context.getCoercedVariables().get(name) == null;
	}

	private static GraphQLCompositeType type(ExecutionContext context, String name) {
		return (GraphQLCompositeType) context.getGraphQLSchema().getType(name);
	}

}
