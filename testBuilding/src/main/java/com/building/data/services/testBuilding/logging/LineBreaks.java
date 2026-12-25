package com.building.data.services.testBuilding.logging;

import java.util.regex.Pattern;

/** Puts text on one line. */
final class LineBreaks {

	/** Every character some viewer treats as the end of a line. */
	private static final Pattern BREAKS = Pattern.compile("\\R+");

	private LineBreaks() {
	}

	static String remove(String text) {
		return text == null ? null : BREAKS.matcher(text).replaceAll(" ");
	}

}
