/*
 * Forge Auto Renaming Tool
 * Copyright (c) 2021
 *
 * This library is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation version 2.1
 * of the License.
 *
 * This library is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the GNU
 * Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public
 * License along with this library; if not, write to the Free Software
 * Foundation, Inc., 51 Franklin Street, Fifth Floor, Boston, MA  02110-1301  USA
 */

package net.minecraftforge.fart.api;


/**
 * upstream: net.minecraftforge:ForgeAutoRenamingTool:0.1.22（Forge 1.20.1 生态固定版本，见 tools/shim-surface/upstream-src.manifest）——
 * 由上游 sources jar 移植；只做本仓编译期所需的最小改写。
 */
import java.io.File;
import java.util.function.Consumer;

import net.minecraftforge.fart.internal.RenamerBuilder;

public interface Renamer {
    void run();

    static Builder builder() {
        return new RenamerBuilder();
    }

    public interface Builder {
        Builder input(File value);
        Builder output(File value);
        Builder lib(File value);
        Builder map(File value);
        Builder add(Transformer value);
        Builder add(Transformer.Factory factory);
        Builder threads(int value);
        Builder logger(Consumer<String> out);
        Builder debug(Consumer<String> debug);
        Renamer build();
            // region forge1211gen2 net/minecraftforge/fart/api/Renamer$Builder
        default net.minecraftforge.fart.api.Renamer.Builder addClassProvider(net.minecraftforge.fart.api.ClassProvider a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fart.api.Renamer.Builder#addClassProvider(Lnet/minecraftforge/fart/api/ClassProvider;)Lnet/minecraftforge/fart/api/Renamer$Builder;");
        }
        default net.minecraftforge.fart.api.Renamer.Builder setCollectAbstractParams(boolean a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fart.api.Renamer.Builder#setCollectAbstractParams(Z)Lnet/minecraftforge/fart/api/Renamer$Builder;");
        }
        default net.minecraftforge.fart.api.Renamer.Builder withJvmClasspath() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fart.api.Renamer.Builder#withJvmClasspath()Lnet/minecraftforge/fart/api/Renamer$Builder;");
        }
        // endregion forge1211gen2
    }
    // region forge1211gen2 net/minecraftforge/fart/api/Renamer
    default void run(java.io.File a0, java.io.File a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fart.api.Renamer#run(Ljava/io/File;Ljava/io/File;)V");
    }
    // endregion forge1211gen2
}
