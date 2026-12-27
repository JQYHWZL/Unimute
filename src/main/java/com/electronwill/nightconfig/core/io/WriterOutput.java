/*
 * upstream: com.electronwill.night-config:core:3.6.4（上游 sources jar；jar sha256=1bc71c67b54ba9c8e5030b3ddaef7dee16ae43fee6850368f76b0cffef819700）
 * 按上游源码原样移植，不做空壳与改写。
 */
package com.electronwill.nightconfig.core.io;

import java.io.IOException;
import java.io.Writer;

/**
 * Writes the characters in a {@link Writer}.
 *
 * @author TheElectronWill
 */
public final class WriterOutput implements CharacterOutput {
	private final Writer writer;

	public WriterOutput(Writer writer) {
		this.writer = writer;
	}

	@Override
	public void write(char c) {
		try {
			writer.write(c);
		} catch (IOException e) {
			throw new WritingException(e);
		}
	}

	@Override
	public void write(char[] chars, int offset, int length) {
		try {
			writer.write(chars, offset, length);
		} catch (IOException e) {
			throw new WritingException(e);
		}
	}

	@Override
	public void write(String s, int offset, int length) {
		try {
			writer.write(s, offset, length);
		} catch (IOException e) {
			throw new WritingException(e);
		}
	}
}