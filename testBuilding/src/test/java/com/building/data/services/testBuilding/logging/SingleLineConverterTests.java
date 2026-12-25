package com.building.data.services.testBuilding.logging;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;

import ch.qos.logback.classic.LoggerContext;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.LoggerFactory;

import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.logging.LoggingSystem;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/** Logs through logback-spring.xml, so the registration of both converters is covered. */
@ExtendWith(OutputCaptureExtension.class)
class SingleLineConverterTests {

	@SpringBootConfiguration
	static class Empty {
	}

	private static void log(String breaks, String... properties) {
		try (var context = new SpringApplicationBuilder(Empty.class).web(WebApplicationType.NONE).run(properties)) {
			var cause = new IllegalStateException("cause" + breaks + "FORGED cause");
			var failure = new IllegalArgumentException("outer" + breaks + "FORGED outer", cause);
			failure.addSuppressed(new IllegalStateException("kept" + breaks + "FORGED suppressed"));
			LoggerFactory.getLogger(SingleLineConverterTests.class)
					.warn("said {}", "hello" + breaks + "FORGED message", failure);
		}
	}

	@ParameterizedTest
	@ValueSource(strings = { "\n", "\r", "\r\n", "\u0085", "\u2028", "\u001b", "\u001c", "\u000b" })
	void noTextStartsANewLine(String breaks, CapturedOutput output) {
		log(breaks);

		assertThat(output.getAll())
				.contains("hello FORGED message", "outer FORGED outer", "cause FORGED cause", "kept FORGED suppressed");
		// The stack frames are still there, one to a line.
		assertThat(output.getAll().lines()).anyMatch(line -> line.startsWith("\tat "));
	}

	@ParameterizedTest
	@ValueSource(strings = { "%m%n", "%msg%n", "%message%n" })
	void everySpellingOfTheMessageIsCovered(String pattern, CapturedOutput output) {
		// As in the log file test: logging has to be set up again to read the pattern.
		LoggingSystem logging = LoggingSystem.get(getClass().getClassLoader());
		logging.cleanUp();
		try {
			log("\n", "--logging.pattern.console=" + pattern);

			assertThat(output.getAll()).contains("hello FORGED message");
		}
		finally {
			logging.cleanUp();
			System.clearProperty("CONSOLE_LOG_PATTERN");
		}
	}

	@Test
	void aConfiguredLogFileIsStillWritten(@TempDir Path dir) throws Exception {
		Path file = dir.resolve("app.log");

		// An earlier test has set logging up, and it is only set up again after a clean-up.
		LoggingSystem logging = LoggingSystem.get(getClass().getClassLoader());
		logging.cleanUp();
		try {
			log("\n", "--logging.file.name=" + file);

			assertThat(Files.readString(file)).contains("hello FORGED message");
		}
		finally {
			logging.cleanUp();
			// Releases the file and stops later tests writing to it.
			((LoggerContext) LoggerFactory.getILoggerFactory()).reset();
			System.clearProperty("LOG_FILE");
		}
	}

}
