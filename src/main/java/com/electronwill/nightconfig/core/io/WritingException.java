/*
 * upstream: com.electronwill.night-config:core:3.6.4（上游 sources jar；jar sha256=1bc71c67b54ba9c8e5030b3ddaef7dee16ae43fee6850368f76b0cffef819700）
 * 按上游源码原样移植，不做空壳与改写。
 */
package com.electronwill.nightconfig.core.io;

/**
 * Thrown whan a writing operation fails.
 *
 * @author TheElectronWill
 */
public class WritingException extends RuntimeException {
	public WritingException(String message) {
		super(message);
	}

	public WritingException(String message, Throwable cause) {
		super(message, cause);
	}

	public WritingException(Throwable cause) {
		this("Failed to write data: ", cause);
	}
}