package org.spongepowered.asm.mixin.transformer.debug;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;

import org.jetbrains.java.decompiler.main.extern.IBytecodeProvider;

/**
 * Upstream Mixin 0.8.5/0.8.7 anonymous bytecode provider used by
 * RuntimeDecompiler. Reads and caches the class bytes from the supplied
 * external path, matching upstream behaviour.
 */
class RuntimeDecompiler$1 implements IBytecodeProvider {

    private byte[] byteCode;

    @Override
    public byte[] getBytecode(String externalPath, String internalPath) throws IOException {
        if (this.byteCode == null) {
            this.byteCode = Files.readAllBytes(new File(externalPath).toPath());
        }
        return this.byteCode;
    }

}
