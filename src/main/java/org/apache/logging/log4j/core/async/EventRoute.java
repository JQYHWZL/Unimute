/*
 * upstream: Apache Log4j 2.19.0（log4j-api / log4j-core / log4j-slf4j2-impl）；本文件按该版本对标。
 */
// postpass UNIM-404: generated missing upstream type org/apache/logging/log4j/core/async/EventRoute (B3)
package org.apache.logging.log4j.core.async;

public enum EventRoute {
    ENQUEUE,
    SYNCHRONOUS,
    DISCARD;
    private EventRoute() {
    }
}
