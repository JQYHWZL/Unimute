package cpw.mods.modlauncher;

/**
 * 上游 {@code cpw.mods:modlauncher:10.0.9}（sha256=a9b3dcde1434d02702a251ef1d0671dbc90250b349778e1c27151d86c2a4aa81）里的包内可见类。
 *
 * <p>upstream: cpw.mods.modlauncher.NameMappingServiceHandler（modlauncher 10.0.9）——按名字找名称映射服务，
 * 并把"当前生效的映射"绑定到某个名字上；公开面是构造器 + {@code findNameTranslator} + {@code bindNamingServices}。
 *
 * <p>本类<b>手写</b>：构造器要从模块层里 {@code ServiceLoader} 扫 {@code INameMappingService} 建表。
 *
 * <p>已实现：无。
 * 未实现：构造器、{@code findNameTranslator}、{@code bindNamingServices} —— 抛
 * {@code UnsupportedOperationException}（码 {@code SHIM_MEMBER_UNIMPLEMENTED}）。
 * 我们的 mojmap↔intermediary 投影由 {@code dev.unimute.preflight.selector} 自己做，不经过这套服务发现。
 */
class NameMappingServiceHandler {

    public NameMappingServiceHandler(ModuleLayerHandler moduleLayerHandler) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 本成员语义未实现 cpw.mods.modlauncher.NameMappingServiceHandler#<init>(Lcpw/mods/modlauncher/ModuleLayerHandler;)V");
    }

    public java.util.Optional<java.util.function.BiFunction<cpw.mods.modlauncher.api.INameMappingService.Domain, String, String>>
            findNameTranslator(String name) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 本成员语义未实现 cpw.mods.modlauncher.NameMappingServiceHandler#findNameTranslator(Ljava/lang/String;)Ljava/util/Optional;");
    }

    public void bindNamingServices(String name) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 本成员语义未实现 cpw.mods.modlauncher.NameMappingServiceHandler#bindNamingServices(Ljava/lang/String;)V");
    }
}
