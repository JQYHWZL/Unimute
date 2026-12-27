package org.jetbrains.java.decompiler.main.extern;

import java.io.IOException;

/**
 * Minimal Fernflower bytecode provider surface used by Mixin
 * RuntimeDecompiler$1.
 */
public interface IBytecodeProvider {

    byte[] getBytecode(String externalPath, String internalPath) throws IOException;

}
