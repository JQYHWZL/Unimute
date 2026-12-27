package org.jetbrains.java.decompiler.main.extern;

/**
 * Minimal Fernflower logger surface used by the Mixin 0.8.5/0.8.7
 * RuntimeDecompiler bridge. The real Fernflower jar is not on the 1.20.1
 * compile view; only the nested Severity enum is needed by the shim surface.
 */
public abstract class IFernflowerLogger {

    public enum Severity {
        TRACE,
        INFO,
        WARN,
        ERROR
    }

    public abstract void writeMessage(String message, Severity severity);

    public abstract void writeMessage(String message, Throwable t);

    public void writeMessage(String message, Severity severity, Throwable t) {
        this.writeMessage(message, severity);
    }

}
