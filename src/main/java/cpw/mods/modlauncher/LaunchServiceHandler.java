package cpw.mods.modlauncher;

/**
 * 上游 {@code cpw.mods:modlauncher:10.0.9}（sha256=a9b3dcde1434d02702a251ef1d0671dbc90250b349778e1c27151d86c2a4aa81）里的包内可见类。
 *
 * <p>upstream: cpw.mods.modlauncher.LaunchServiceHandler（modlauncher 10.0.9）——按名字找 launch handler，
 * 调它建类加载器、再把参数交给它启动；上游公开面为 {@code LaunchServiceHandler(ModuleLayerHandler)} 与
 * {@code findLaunchHandler(String)} / {@code launch(ArgumentHandler, ModuleLayer, TransformingClassLoader, LaunchPluginHandler)}。
 *
 * <p>本类<b>手写</b>：构造器要从模块层里 {@code ServiceLoader} 扫 {@code ILaunchHandlerService}，
 * 生成器不还原这种"扫服务 + 建表"的构造体。
 *
 * <p>已实现：无（这是一个纯调度器，没有可以单独成立的成员）。
 * 未实现：构造器、{@code findLaunchHandler}、{@code launch} —— 抛 {@code UnsupportedOperationException}
 * （码 {@code SHIM_MEMBER_UNIMPLEMENTED}）。注意这与"启动处理器一律答空"不同：那是
 * {@code ILaunchHandlerService} 在本宿主里不装载的事实答复，而这里的类根本不会被实例化。
 */
class LaunchServiceHandler {

    private final java.util.Map<String, LaunchServiceHandlerDecorator> launchHandlerLookup = new java.util.LinkedHashMap<>();

    public LaunchServiceHandler(ModuleLayerHandler moduleLayerHandler) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 本成员语义未实现 cpw.mods.modlauncher.LaunchServiceHandler#<init>(Lcpw/mods/modlauncher/ModuleLayerHandler;)V");
    }

    public java.util.Optional<cpw.mods.modlauncher.api.ILaunchHandlerService> findLaunchHandler(String name) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 本成员语义未实现 cpw.mods.modlauncher.LaunchServiceHandler#findLaunchHandler(Ljava/lang/String;)Ljava/util/Optional;");
    }

    public void launch(ArgumentHandler argumentHandler, ModuleLayer gameLayer,
            TransformingClassLoader classLoader, LaunchPluginHandler pluginHandler) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 本成员语义未实现 cpw.mods.modlauncher.LaunchServiceHandler#launch(Lcpw/mods/modlauncher/ArgumentHandler;Ljava/lang/ModuleLayer;Lcpw/mods/modlauncher/TransformingClassLoader;Lcpw/mods/modlauncher/LaunchPluginHandler;)V");
    }
}
