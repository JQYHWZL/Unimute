/*
 * upstream: com.electronwill.night-config:core:3.6.4（上游 sources jar；jar sha256=1bc71c67b54ba9c8e5030b3ddaef7dee16ae43fee6850368f76b0cffef819700）
 * 按上游源码原样移植，不做空壳与改写。
 */
package com.electronwill.nightconfig.core.io;

/**
 * Thrown when a parsing operation fails.
 *
 * @author TheElectronWill
 */
public class ParsingException extends RuntimeException {
	public ParsingException(String message) {
		super(message);
	}

	public ParsingException(String message, Throwable cause) {
		super(message, cause);
	}

	public static ParsingException readFailed(Throwable cause) {
		return new ParsingException("Failed to parse data from Reader", cause);
	}

	public static ParsingException notEnoughData() {
		return new ParsingException("Not enough data available");
	}
}