package com.building.data.services.testBuilding.logging;

import java.util.regex.Pattern;

/** Puts text on one line. */
final class LineBreaks {

	/**
	 * Line and paragraph separators, and every control character but tab: some viewers and
	 * terminals also break a line on an escape sequence or a separator such as U+001C.
	 */
	private static final Pattern BREAKS = Pattern.compile("[\\p{Cc}\\u2028\\u2029&&[^\\t]]+");

	private LineBreaks() {
	}

	static String remove(String text) {
		return text == null ? null : BREAKS.matcher(text).replaceAll(" ");
	}

}
