/*
 * upstream: com.electronwill.night-config:core:3.6.4（上游 sources jar；jar sha256=1bc71c67b54ba9c8e5030b3ddaef7dee16ae43fee6850368f76b0cffef819700）
 * 按上游源码原样移植，不做空壳与改写。
 */
package com.electronwill.nightconfig.core.utils;

import java.util.Set;
import java.util.function.Function;

/**
 * A TransformingSet applies "just in time" transformations to an {@code Set<InternalV>} in order
 * to make it like an {@code Set<ExternalV>}.
 * <p>
 * The transformations are applied "just in time", that is, the values are converted only when
 * they are used, not during the construction of the TransformingSet.
 *
 * @author TheElectronWill
 * @see TransformingMap
 */
public final class TransformingSet<InternalV, ExternalV>
		extends TransformingCollection<InternalV, ExternalV> implements Set<ExternalV> {
	public TransformingSet(Set<InternalV> internalCollection,
						   Function<? super InternalV, ? extends ExternalV> readTransformation,
						   Function<? super ExternalV, ? extends InternalV> writeTransformation,
						   Function<Object, Object> searchTransformation) {
		super(internalCollection, readTransformation, writeTransformation, searchTransformation);
	}
}