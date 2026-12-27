/*
 * upstream: com.electronwill.night-config:core:3.6.4（上游 sources jar；jar sha256=1bc71c67b54ba9c8e5030b3ddaef7dee16ae43fee6850368f76b0cffef819700）
 * 按上游源码原样移植，不做空壳与改写。
 */
package com.electronwill.nightconfig.core.utils;

import java.util.Map;

/**
 * @author TheElectronWill
 */
public final class ObservedEntry<K, V> extends AbstractObserved implements Map.Entry<K, V> {
	final Map.Entry<K, V> entry;

	protected ObservedEntry(Map.Entry<K, V> entry, Runnable callback) {
		super(callback);
		this.entry = entry;
	}

	@Override
	public K getKey() {
		return entry.getKey();
	}

	@Override
	public V getValue() {
		return entry.getValue();
	}

	@Override
	public V setValue(V value) {
		V result = entry.setValue(value);
		callback.run();
		return result;
	}

	@Override
	public boolean equals(Object obj) {
		return entry.equals(obj);
	}

	@Override
	public int hashCode() {
		return entry.hashCode();
	}
}