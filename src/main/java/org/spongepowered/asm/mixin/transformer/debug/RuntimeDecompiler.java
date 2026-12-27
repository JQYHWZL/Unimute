package org.spongepowered.asm.mixin.transformer.debug;

import java.io.File;
import java.util.jar.Manifest;

/** 上游 {@code RuntimeDecompiler} 壳：只声明类型，无成员实现。 */
public class RuntimeDecompiler {
    protected final org.spongepowered.asm.logging.ILogger logger =
            org.spongepowered.asm.service.MixinService.getService().getLogger("fernflower");

    public RuntimeDecompiler(java.io.File a0) {
    }

    public void decompile(java.io.File a0) {
    }

    public void closeArchive(String a0, String a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " org.spongepowered.asm.mixin.transformer.debug.RuntimeDecompiler#closeArchive(Ljava/lang/String;Ljava/lang/String;)V");
    }

    public void copyEntry(String a0, String a1, String a2, String a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " org.spongepowered.asm.mixin.transformer.debug.RuntimeDecompiler#copyEntry(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;)V");
    }

    public void copyFile(String a0, String a1, String a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " org.spongepowered.asm.mixin.transformer.debug.RuntimeDecompiler#copyFile(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;)V");
    }

    public void createArchive(String a0, String a1, Manifest a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " org.spongepowered.asm.mixin.transformer.debug.RuntimeDecompiler#createArchive(Ljava/lang/String;Ljava/lang/String;Ljava/util/jar/Manifest;)V");
    }

    public void saveClassEntry(String a0, String a1, String a2, String a3, String a4) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " org.spongepowered.asm.mixin.transformer.debug.RuntimeDecompiler#saveClassEntry(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;)V");
    }

    public void saveClassFile(String a0, String a1, String a2, String a3, int[] a4) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " org.spongepowered.asm.mixin.transformer.debug.RuntimeDecompiler#saveClassFile(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;[I)V");
    }

    public void saveDirEntry(String a0, String a1, String a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " org.spongepowered.asm.mixin.transformer.debug.RuntimeDecompiler#saveDirEntry(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;)V");
    }

    public void saveFolder(String a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " org.spongepowered.asm.mixin.transformer.debug.RuntimeDecompiler#saveFolder(Ljava/lang/String;)V");
    }

    public void startReadingClass(String a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " org.spongepowered.asm.mixin.transformer.debug.RuntimeDecompiler#startReadingClass(Ljava/lang/String;)V");
    }

    @Override
    public String toString() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " org.spongepowered.asm.mixin.transformer.debug.RuntimeDecompiler#toString()Ljava/lang/String;");
    }

    public void writeMessage(String a0, Throwable a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " org.spongepowered.asm.mixin.transformer.debug.RuntimeDecompiler#writeMessage(Ljava/lang/String;Ljava/lang/Throwable;)V");
    }
}
