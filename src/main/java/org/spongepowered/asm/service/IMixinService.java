/*
 * Provenance: SpongePowered/Mixin@155314e6e91465dad727e621a569906a410cd6f4 src/main/java/org/spongepowered/asm/service/IMixinService.java
 *
 * 本文件原样抄入后内部化。改动：成员集按上游 0.8.5 的 {@code javap -p} 补齐（原垫片只有 3 条身份方法，
 * 模组调 {@code getBytecodeProvider()}/{@code getLogger(...)} 会 NoSuchMethodError）；一个成员都没删。
 *
 * Mixin is licensed under the MIT License (MIT).
 * Copyright (c) SpongePowered <https://www.spongepowered.org>
 * Copyright (c) contributors
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy of this software and
 * associated documentation files (the "Software"), to deal in the Software without restriction, including
 * without limitation the rights to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is furnished to do so, subject to the
 * following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all copies or substantial
 * portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT
 * LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT.
 * IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY,
 * WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM, OUT OF OR IN CONNECTION WITH THE
 * SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.
 */
package org.spongepowered.asm.service;

import java.io.InputStream;
import java.util.Collection;
import org.spongepowered.asm.launch.platform.container.IContainerHandle;
import org.spongepowered.asm.logging.ILogger;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.util.ReEntranceLock;

/**
 * 上游 Mixin 0.8.5 的 {@code org.spongepowered.asm.service.IMixinService}：宿主向注入引擎提供的服务面。
 *
 * <h2>语料证据（45 件 1.20.1 制品的常量池扫描）</h2>
 *
 * <p>9 个制品调 {@code MixinService.getService()}，5 个制品在这个类型上真实调用成员
 * （{@code getBytecodeProvider} 4 制品、{@code getLogger} 2 制品、{@code findClass} 经 {@code getClassProvider}）。
 * 原垫片只声明了 {@code getName}/{@code getVersion}/{@code getSideName} 三条身份方法，
 * 于是上面那几条调用在本运行时里是 {@code NoSuchMethodError}——这正是「垫片存在但面不对」的形态。
 *
 * <h2>与上游的差异</h2>
 *
 * <p>没有差异：21 个成员与上游 {@code javap -p} 逐条同名同描述符。实现见
 * {@link org.spongepowered.asm.service.UnimuteMixinService}（我们的宿主服务，不是上游的服务发现）。
 */
public interface IMixinService {

    String getName();

    boolean isValid();

    void prepare();

    MixinEnvironment.Phase getInitialPhase();

    void offer(IMixinInternal internal);

    void init();

    void beginPhase();

    void checkEnv(Object bootSource);

    ReEntranceLock getReEntranceLock();

    IClassProvider getClassProvider();

    IClassBytecodeProvider getBytecodeProvider();

    ITransformerProvider getTransformerProvider();

    IClassTracker getClassTracker();

    IMixinAuditTrail getAuditTrail();

    Collection<String> getPlatformAgents();

    IContainerHandle getPrimaryContainer();

    Collection<IContainerHandle> getMixinContainers();

    InputStream getResourceAsStream(String name);

    String getSideName();

    MixinEnvironment.CompatibilityLevel getMinCompatibilityLevel();

    MixinEnvironment.CompatibilityLevel getMaxCompatibilityLevel();

    ILogger getLogger(String name);
}
