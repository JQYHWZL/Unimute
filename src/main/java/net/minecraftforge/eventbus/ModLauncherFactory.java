package net.minecraftforge.eventbus;

import cpw.mods.modlauncher.Launcher;
import cpw.mods.modlauncher.api.IModuleLayerManager;
import java.lang.reflect.Method;
import java.util.Optional;
import org.objectweb.asm.tree.ClassNode;

/**
 * 事件监听包装类工厂（对标 {@code net.minecraftforge:eventbus:6.2.33} 里同名类，按反编译源对齐）：
 * 待生成的包装类名与回调方法记在 {@code PENDING} 里，等 ModLauncher 把那个类交过来时再补字节码。
 */
public class ModLauncherFactory extends ClassLoaderFactory {
    private static final net.minecraftforge.eventbus.internal.Cache PENDING =
            net.minecraftforge.eventbus.internal.Cache.create();
    private Optional<ClassLoader> gameClassLoader = null;

    @Override
    protected Class<?> createWrapper(Method callback) {
        this.enqueueWrapper(callback);
        String name = this.getUniqueName(callback);
        try {
            return Class.forName(name, true, this.getClassLoader());
        } catch (ClassNotFoundException e) {
            throw new RuntimeException(e);
        }
    }

    private void enqueueWrapper(Method callback) {
        String name = this.getUniqueName(callback);
        PENDING.computeIfAbsent(name, k -> callback);
    }

    public static boolean hasPendingWrapperClass(String className) {
        return PENDING.get(className) != null;
    }

    public static void processWrapperClass(String className, ClassNode node) {
        Method meth = (Method) PENDING.get(className);
        transformNode(className, meth, node);
    }

    private ClassLoader getClassLoader() {
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        if (loader != null) {
            return loader;
        }
        if (this.gameClassLoader == null) {
            ModuleLayer gameLayer = Launcher.INSTANCE.findLayerManager()
                    .flatMap(lm -> lm.getLayer(IModuleLayerManager.Layer.GAME)).orElseThrow();
            this.gameClassLoader = gameLayer.modules().stream().findFirst().map(Module::getClassLoader);
        }
        return this.gameClassLoader.orElse(null);
    }
}
