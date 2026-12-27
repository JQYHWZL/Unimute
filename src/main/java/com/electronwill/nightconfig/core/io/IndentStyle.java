/*
 * upstream: com.electronwill.night-config:core:3.6.4（上游 sources jar；jar sha256=1bc71c67b54ba9c8e5030b3ddaef7dee16ae43fee6850368f76b0cffef819700）
 * 按上游源码原样移植，不做空壳与改写。
 */
package com.electronwill.nightconfig.core.io;

/**
 * A style of indent.
 *
 * @author TheElectronWill
 */
public enum IndentStyle {
	/**
	 * 1 indent = 1 tab character
	 */
	TABS('\t'),
	/**
	 * 1 indent = 2 spaces
	 */
	SPACES_2(' ', ' '),
	/**
	 * 1 indent = 4 spaces
	 */
	SPACES_4(' ', ' ', ' ', ' '),
	/**
	 * 1 indent = 8 spaces
	 */
	SPACES_8(' ', ' ', ' ', ' ', ' ', ' ', ' ', ' ');

	public final char[] chars;

	IndentStyle(char... chars) {
		this.chars = chars;
	}
}