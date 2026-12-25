package net.minecraftforge.registries;

import net.minecraft.class_2960;
import net.minecraftforge.fml.util.EnhancedRuntimeException;

/**
 * 上游 {@code GameData$1}：注册表回退失败时抛出的异常，带「从哪套表找到、找到哪套表」的堆栈附录。
 *
 * <p>上游在匿名子类里覆写 {@code printStackTrace(WrappedPrintStream)}；这里按同样语义把两份表名表
 * 逐行印出来。
 */
class GameData$1 extends EnhancedRuntimeException {

    private static final long serialVersionUID = 1L;

    private final class_2960 registryName;
    private final RegistryManager from;
    private final RegistryManager to;

    GameData$1(String message, class_2960 registryName, RegistryManager from, RegistryManager to) {
        super(message);
        this.registryName = registryName;
        this.from = from;
        this.to = to;
    }

    @Override
    protected void printStackTrace(EnhancedRuntimeException.WrappedPrintStream stream) {
        stream.println("Found registry: " + registryName);
        stream.println("Found From:");
        for (class_2960 name : from.registryNames()) {
            stream.println("  " + name);
        }
        stream.println("Found To:");
        for (class_2960 name : to.registryNames()) {
            stream.println("  " + name);
        }
    }
}
