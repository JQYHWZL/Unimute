package net.minecraftforge.fml.loading.log4j;

import cpw.mods.modlauncher.api.NamedPath;
import cpw.mods.modlauncher.serviceapi.ILaunchPluginService;
import java.util.EnumSet;
import org.objectweb.asm.Type;
import org.slf4j.LoggerFactory;

/**
 * 启动期把 SLF4J 的 logger 工厂按正确类加载器初始化一次（对标
 * {@code net.minecraftforge:fmlloader:1.20.1-47.4.28} 里同名类，按反编译源对齐）。
 */
public class SLF4JFixerLaunchPluginService implements ILaunchPluginService {
    private static final EnumSet<ILaunchPluginService.Phase> NO_PHASES =
            EnumSet.noneOf(ILaunchPluginService.Phase.class);

    public String name() {
        return "slf4jfixer";
    }

    public EnumSet<ILaunchPluginService.Phase> handlesClass(Type classType, boolean isEmpty) {
        return NO_PHASES;
    }

    public void initializeLaunch(ILaunchPluginService.ITransformerLoader transformerLoader,
            NamedPath[] specialPaths) {
        Thread curThread = Thread.currentThread();
        ClassLoader contextClassLoader = curThread.getContextClassLoader();
        curThread.setContextClassLoader(this.getClass().getClassLoader());
        LoggerFactory.getILoggerFactory();
        curThread.setContextClassLoader(contextClassLoader);
    }
}
