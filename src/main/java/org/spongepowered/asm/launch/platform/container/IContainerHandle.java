/*
 * Provenance: SpongePowered/Mixin@155314e6e91465dad727e621a569906a410cd6f4 src/main/java/org/spongepowered/asm/launch/platform/container/IContainerHandle.java
 *
 * 本文件原样抄入后内部化：两条成员与上游一致；无改动。
 *
 * Mixin is licensed under the MIT License (MIT). Copyright (c) SpongePowered, contributors.
 * 完整许可原文见 org/spongepowered/asm/service/IMixinService.java 文件头。
 */
package org.spongepowered.asm.launch.platform.container;

import java.util.Collection;

/**
 * 上游 Mixin 0.8.5 的 {@code org.spongepowered.asm.launch.platform.container.IContainerHandle}：
 * 注入容器（模组制品）的句柄，模组用它问「我这一份容器的属性」。
 */
public interface IContainerHandle {

    String getAttribute(String name);

    Collection<IContainerHandle> getNestedContainers();
}
