package com.building.data.services.testBuilding.logging;

import ch.qos.logback.classic.pattern.MessageConverter;
import ch.qos.logback.classic.spi.ILoggingEvent;

/**
 * Logback's {@code %m} without line breaks, so that text from a caller cannot forge a log
 * line. Registered in logback-spring.xml.
 */
public class SingleLineMessageConverter extends MessageConverter {

	@Override
	public String convert(ILoggingEvent event) {
		return LineBreaks.remove(super.convert(event));
	}

}
