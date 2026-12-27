/*
 * Copyright (c) Forge Development LLC
 * SPDX-License-Identifier: LGPL-2.1-only
 */
package net.minecraftforge.installertools;


/**
 * <p>upstream: net.minecraftforge:installertools:1.4.1（Forge 1.20.1 生态固定版本，见 tools/shim-surface/upstream-src.manifest）——
 * 由上游 sources jar 移植；只做本仓编译期所需的最小改写。
 */
import java.io.IOException;

public abstract class Task {
    public abstract void process(String[] args) throws IOException;

    protected void error(String message) {
        log(message);
        throw new RuntimeException(message);
    }

    protected void log(String message) {
        System.out.println(message);
    }
}
