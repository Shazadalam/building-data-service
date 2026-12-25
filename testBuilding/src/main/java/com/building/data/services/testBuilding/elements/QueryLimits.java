package com.building.data.services.testBuilding.elements;

import graphql.validation.QueryComplexityLimits;
import org.springframework.context.annotation.Configuration;

/**
 * Caps how deep and how wide a GraphQL query may be. host and hosted point back at each
 * other, and aliases can repeat a field any number of times.
 * <p>
 * Uses graphql-java's validation limits, which count a fragment every time it is used, so
 * a rejected query fetches nothing. They are set as the library-wide default, which covers
 * every way of running a query, not only HTTP requests.
 */
@Configuration
public class QueryLimits {

	/** Counts fields, root included: elements { host { id } } is depth 3. */
	static final int MAX_DEPTH = 6;

	/** Fields selected at every level: elements { id } is 2. */
	static final int MAX_FIELDS = 100;

	static {
		QueryComplexityLimits.setDefaultLimits(
				QueryComplexityLimits.newLimits().maxDepth(MAX_DEPTH).maxFieldsCount(MAX_FIELDS).build());
	}

}
