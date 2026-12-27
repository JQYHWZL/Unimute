/*
 * upstream: com.electronwill.night-config:core:3.6.4（上游 sources jar；jar sha256=1bc71c67b54ba9c8e5030b3ddaef7dee16ae43fee6850368f76b0cffef819700）
 * 按上游源码原样移植，不做空壳与改写。
 */
package com.electronwill.nightconfig.core.utils;

import java.util.Iterator;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * A TransformingIterator applies "just in time" transformations to an {@code Interator<InternalV>}
 * in order to make it like an {@code Interator<ExternalV>}.
 * <p>
 * The transformations are applied "just in time", that is, the values are converted only when
 * they are used, not during the construction of the TransformingIterator.
 *
 * @author TheElectronWill
 * @see TransformingMap
 */
public final class TransformingIterator<InternalV, ExternalV> implements Iterator<ExternalV> {
	private final Function<? super InternalV, ? extends ExternalV> readTransformation;
	private final Iterator<InternalV> internalIterator;

	public TransformingIterator(Iterator<InternalV> internalIterator,
								Function<? super InternalV, ? extends ExternalV> readTransformation) {
		this.readTransformation = readTransformation;
		this.internalIterator = internalIterator;
	}

	@Override
	public boolean hasNext() {
		return internalIterator.hasNext();
	}

	@Override
	public ExternalV next() {
		return readTransformation.apply(internalIterator.next());
	}

	@Override
	public void remove() {
		internalIterator.remove();
	}

	@Override
	public void forEachRemaining(Consumer<? super ExternalV> action) {
		internalIterator.forEachRemaining(
				internalV -> action.accept(readTransformation.apply(internalV)));
	}
}