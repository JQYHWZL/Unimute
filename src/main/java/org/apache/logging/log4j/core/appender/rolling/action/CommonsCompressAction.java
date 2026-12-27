/*
 * Licensed to the Apache Software Foundation (ASF) under one or more
 * contributor license agreements. See the NOTICE file distributed with
 * this work for additional information regarding copyright ownership.
 * The ASF licenses this file to You under the Apache license, Version 2.0
 * (the "License"); you may not use this file except in compliance with
 * the License. You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the license for the specific language governing permissions and
 * limitations under the license.
 */

/*
 * upstream: Apache Log4j 2.19.0（log4j-api / log4j-core / log4j-slf4j2-impl）；本文件按该版本对标。
 */
package org.apache.logging.log4j.core.appender.rolling.action;

import java.io.File;
import java.util.Objects;

/**
 * Compresses a file using bzip2 compression.
 *
 * <p>上游 2.19.0 的 {@code execute} 走 {@code org.apache.commons.compress} 的
 * {@code CompressorStreamFactory}。本运行期把 commons-compress 当作可选依赖、不带它的类，
 * 所以压缩执行这一条仍按「语义未实现」拒绝；取值与 {@code toString} 是真实现（它们不碰可选依赖）。
 */
public final class CommonsCompressAction extends AbstractAction {

    /**
     * Compressor name. One of "gz", "bzip2", "xz", "pack200" or "deflate".
     */
    private final String name;

    /**
     * Source file.
     */
    private final File source;

    /**
     * Destination file.
     */
    private final File destination;

    /**
     * If true, attempt to delete file on completion.
     */
    private final boolean deleteSource;

    /**
     * Creates new instance of Bzip2CompressAction.
     *
     * @param name the compressor name. One of "gz", "bzip2", "xz", "pack200", or "deflate".
     * @param source file to compress, may not be null.
     * @param destination compressed file, may not be null.
     * @param deleteSource if true, attempt to delete file on completion. Failure to delete does not cause an exception
     *            to be thrown or affect return value.
     */
    public CommonsCompressAction(final String name, final File source, final File destination,
            final boolean deleteSource) {
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(destination, "destination");
        this.name = name;
        this.source = source;
        this.destination = destination;
        this.deleteSource = deleteSource;
    }

    /**
     * Compresses.
     *
     * @return true if successfully compressed.
     */
    @Override
    public boolean execute() {
        return execute(name, source, destination, deleteSource);
    }

    /**
     * Compresses a file.
     *
     * @param name the compressor name, i.e. "gz", "bzip2", "xz", "pack200", or "deflate".
     * @param source file to compress, may not be null.
     * @param destination compressed file, may not be null.
     * @param deleteSource if true, attempt to delete file on completion. Failure to delete does not cause an exception
     *            to be thrown or affect return value.
     *
     * @return true if source file compressed.
     */
    public static boolean execute(final String name, final File source, final File destination,
            final boolean deleteSource) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 本成员依赖可选依赖 org.apache.commons:commons-compress（压缩流工厂），本运行期不带该库："
                + " org.apache.logging.log4j.core.appender.rolling.action.CommonsCompressAction"
                + "#execute(Ljava/lang/String;Ljava/io/File;Ljava/io/File;Z)Z");
    }

    /**
     * Reports exception.
     *
     * @param ex exception.
     */
    @Override
    protected void reportException(final Exception ex) {
        LOGGER.warn("Exception during " + name + " compression of '" + source + "'.", ex);
    }

    @Override
    public String toString() {
        return CommonsCompressAction.class.getSimpleName() + '[' + source + " to " + destination
                + ", deleteSource=" + deleteSource + ']';
    }

    public String getName() {
        return name;
    }

    public File getSource() {
        return source;
    }

    public File getDestination() {
        return destination;
    }

    public boolean isDeleteSource() {
        return deleteSource;
    }

}
