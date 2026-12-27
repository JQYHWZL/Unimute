/*
 * upstream: com.electronwill.night-config:core:3.6.4（上游 sources jar；jar sha256=1bc71c67b54ba9c8e5030b3ddaef7dee16ae43fee6850368f76b0cffef819700）
 * 按上游源码原样移植，不做空壳与改写。
 */
package com.electronwill.nightconfig.core.io;

/**
 * A style of newline.
 *
 * @author TheElectronWill
 */
public enum NewlineStyle {
	/**
	 * LF character '\n'
	 */
	UNIX('\n'),
	/**
	 * CRLF sequence "\r\n"
	 */
	WINDOWS('\r', '\n');

	public final char[] chars;

	NewlineStyle(char... chars) {
		this.chars = chars;
	}

	/**
	 * @return the system's newline
	 */
	public static NewlineStyle system() {
		String systemNewline = System.getProperty("line.separator");
		return (systemNewline.equals("\r\n")) ? WINDOWS : UNIX;
	}
}
