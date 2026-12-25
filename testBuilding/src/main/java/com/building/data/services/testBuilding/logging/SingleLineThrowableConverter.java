package com.building.data.services.testBuilding.logging;

import java.util.Arrays;

import ch.qos.logback.classic.spi.IThrowableProxy;
import ch.qos.logback.classic.spi.StackTraceElementProxy;

import org.springframework.boot.logging.logback.ExtendedWhitespaceThrowableProxyConverter;

/**
 * Spring Boot's {@code %wEx} with each exception message on one line. The stack frames keep
 * their own lines. Registered in logback-spring.xml.
 */
public class SingleLineThrowableConverter extends ExtendedWhitespaceThrowableProxyConverter {

	@Override
	protected String throwableProxyToString(IThrowableProxy throwable) {
		return super.throwableProxyToString(new SingleLine(throwable));
	}

	private record SingleLine(IThrowableProxy source) implements IThrowableProxy {

		@Override
		public String getMessage() {
			return LineBreaks.remove(this.source.getMessage());
		}

		@Override
		public String getOverridingMessage() {
			return LineBreaks.remove(this.source.getOverridingMessage());
		}

		@Override
		public String getClassName() {
			return this.source.getClassName();
		}

		@Override
		public StackTraceElementProxy[] getStackTraceElementProxyArray() {
			return this.source.getStackTraceElementProxyArray();
		}

		@Override
		public int getCommonFrames() {
			return this.source.getCommonFrames();
		}

		@Override
		public IThrowableProxy getCause() {
			return this.source.getCause() == null ? null : new SingleLine(this.source.getCause());
		}

		@Override
		public IThrowableProxy[] getSuppressed() {
			return this.source.getSuppressed() == null ? null
					: Arrays.stream(this.source.getSuppressed()).map(SingleLine::new).toArray(IThrowableProxy[]::new);
		}

		@Override
		public boolean isCyclic() {
			return this.source.isCyclic();
		}

	}

}
