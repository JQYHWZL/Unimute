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
package org.apache.logging.log4j.util;

import java.lang.invoke.MethodHandles.Lookup;
import java.lang.reflect.Method;
import java.util.Collection;
import java.util.stream.Stream;

import org.apache.logging.log4j.status.StatusLogger;

/**
 * 上游 log4j-api 2.19.0 的 {@code OsgiServiceLocator}：OSGi 服务发现。
 *
 * <p>本仓不带 OSGi 依赖，所以把上游对 {@code org.osgi.framework.*} 的直接引用改成反射：
 * 有 OSGi 时按上游语义取服务（{@code FrameworkUtil.getBundle} → {@code BundleContext.getServiceReferences}），
 * 没有时与上游 {@code OSGI_AVAILABLE=false} 时一样返回空流——这是「OSGi 不存在 = 没有 OSGi 服务」的真实答案，
 * 不是吞异常后的假值。
 */
public class OsgiServiceLocator {

    private static final boolean OSGI_AVAILABLE = checkOsgiAvailable();

    private static boolean checkOsgiAvailable() {
        try {
            Class.forName("org.osgi.framework.Bundle");
            return true;
        } catch (ClassNotFoundException | LinkageError e) {
            return false;
        }
    }

    public static boolean isAvailable() {
        return OSGI_AVAILABLE;
    }

    public static <T> Stream<T> loadServices(final Class<T> serviceType, final Lookup lookup) {
        return loadServices(serviceType, lookup, true);
    }

    public static <T> Stream<T> loadServices(final Class<T> serviceType, final Lookup lookup, final boolean verbose) {
        if (!OSGI_AVAILABLE) {
            return Stream.empty();
        }
        try {
            Class<?> frameworkUtil = Class.forName("org.osgi.framework.FrameworkUtil");
            Method getBundle = frameworkUtil.getMethod("getBundle", Class.class);
            Object bundle = getBundle.invoke(null, lookup.lookupClass());
            if (bundle == null) {
                return Stream.empty();
            }
            Object ctx = bundle.getClass().getMethod("getBundleContext").invoke(bundle);
            if (ctx == null) {
                return Stream.empty();
            }
            Method getRefs = ctx.getClass().getMethod("getServiceReferences", Class.class, String.class);
            Collection<?> refs = (Collection<?>) getRefs.invoke(ctx, serviceType, null);
            if (refs == null) {
                return Stream.empty();
            }
            Method getService = ctx.getClass().getMethod("getService", Class.forName("org.osgi.framework.ServiceReference"));
            return refs.stream().map(ref -> serviceType.cast(invokeGetService(getService, ctx, ref)));
        } catch (Throwable e) {
            if (verbose) {
                StatusLogger.getLogger().error("Unable to load OSGI services for service {}", serviceType, e);
            }
            return Stream.empty();
        }
    }

    private static Object invokeGetService(final Method getService, final Object ctx, final Object ref) {
        try {
            return getService.invoke(ctx, ref);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("OSGi getService 调用失败", e);
        }
    }
}
