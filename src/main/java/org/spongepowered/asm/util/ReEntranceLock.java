/*
 * Provenance: SpongePowered/Mixin@155314e6e91465dad727e621a569906a410cd6f4 src/main/java/org/spongepowered/asm/util/ReEntranceLock.java
 *
 * 本文件原样抄入后内部化：逐方法抄入（深度计数 + 越界信号量），只去掉上游 javadoc，逻辑一字未改。
 *
 * Mixin is licensed under the MIT License (MIT). Copyright (c) SpongePowered, contributors.
 * 完整许可原文见 org/spongepowered/asm/service/IMixinService.java 文件头。
 */
package org.spongepowered.asm.util;

/**
 * 上游 Mixin 0.8.5 的 {@code org.spongepowered.asm.util.ReEntranceLock}：重入锁（深度计数 + 越界信号量）。
 *
 * <p>注入引擎与元数据服务共用一个实例，防止「变换过程中又被要求变换同一个类」无限递归。
 * 行为逐方法与上游一致：{@code push()} 先自增再 {@code checkAndSet()}；{@code pop()} 在深度 0 时抛
 * {@link IllegalStateException}（上游同一句）；{@code check()} 判 {@code depth > maxDepth}。
 */
public class ReEntranceLock {

    private final int maxDepth;
    private int depth = 0;
    private boolean semaphore = false;

    public ReEntranceLock(int maxDepth) {
        this.maxDepth = maxDepth;
    }

    public int getMaxDepth() {
        return this.maxDepth;
    }

    public int getDepth() {
        return this.depth;
    }

    public ReEntranceLock push() {
        this.depth++;
        this.checkAndSet();
        return this;
    }

    public ReEntranceLock pop() {
        if (this.depth == 0) {
            throw new IllegalStateException("ReEntranceLock pop() with zero depth");
        }
        this.depth--;
        return this;
    }

    public boolean check() {
        return this.depth > this.maxDepth;
    }

    public boolean checkAndSet() {
        return this.semaphore |= this.check();
    }

    public ReEntranceLock set() {
        this.semaphore = true;
        return this;
    }

    public boolean isSet() {
        return this.semaphore;
    }

    public ReEntranceLock clear() {
        this.semaphore = false;
        return this;
    }
}
