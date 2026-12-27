package org.spongepowered.asm.mixin.transformer.debug;

import java.io.File;
import java.util.jar.Manifest;

import org.jetbrains.java.decompiler.main.extern.IFernflowerLogger;
import org.spongepowered.asm.logging.Level;

/** 上游 {@code RuntimeDecompiler} 壳：只声明类型，无成员实现。 */
public class RuntimeDecompiler {
    private static final org.spongepowered.asm.logging.Level[] SEVERITY_LEVELS = {
            Level.TRACE, Level.INFO, Level.WARN, Level.ERROR
    };

    protected final org.spongepowered.asm.logging.ILogger logger =
            org.spongepowered.asm.service.MixinService.getService().getLogger("fernflower");

    public void writeMessage(String message, IFernflowerLogger.Severity severity) {
        this.logger.log(SEVERITY_LEVELS[severity.ordinal()], message);
    }

    public void writeMessage(String message, IFernflowerLogger.Severity severity, Throwable t) {
        this.logger.log(SEVERITY_LEVELS[severity.ordinal()], message,
                severity == IFernflowerLogger.Severity.ERROR ? t : null);
    }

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

    public void writeMessage(String message, Throwable t) {
        this.logger.warn("{} {}: {}", message, t.getClass().getSimpleName(), t.getMessage());
    }
}
