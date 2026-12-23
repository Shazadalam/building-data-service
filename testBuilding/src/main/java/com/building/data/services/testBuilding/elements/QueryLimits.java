package com.building.data.services.testBuilding.elements;

import graphql.analysis.MaxQueryDepthInstrumentation;
import graphql.execution.instrumentation.Instrumentation;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** host and hosted point back at each other, so query nesting has to be capped. */
@Configuration
public class QueryLimits {

	/** Counts fields, root included: elements { host { id } } is depth 3. */
	static final int MAX_DEPTH = 6;

	@Bean
	Instrumentation maxQueryDepth() {
		return new MaxQueryDepthInstrumentation(MAX_DEPTH);
	}

}
