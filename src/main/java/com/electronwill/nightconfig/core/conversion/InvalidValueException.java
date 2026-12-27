/*
 * upstream: com.electronwill.night-config:core:3.6.4（上游 sources jar；jar sha256=1bc71c67b54ba9c8e5030b3ddaef7dee16ae43fee6850368f76b0cffef819700）
 * 按上游源码原样移植，不做空壳与改写。
 */
package com.electronwill.nightconfig.core.conversion;

/**
 * Thrown when a value that is associated to a field, or that should become associated to a
 * field, doesn't conform to the @Spec(something) annotation of that field.
 *
 * @author TheElectronWill
 */
public final class InvalidValueException extends RuntimeException {
	public InvalidValueException(String message) {
		super(message);
	}

	public InvalidValueException(String message, Throwable cause) {
		super(message, cause);
	}

	/**
	 * Creates a new InvalidException with a formatted message.
	 *
	 * @param messageFormat a format string
	 * @param args          the arguments
	 * @see String#format(String, Object...)
	 */
	public InvalidValueException(String messageFormat, Object... args) {
		super(String.format(messageFormat, args));
	}
}