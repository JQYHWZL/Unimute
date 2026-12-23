package cpw.mods.modlauncher;

/**
 * 上游 {@code cpw.mods:modlauncher:10.0.9}（sha256=a9b3dcde1434d02702a251ef1d0671dbc90250b349778e1c27151d86c2a4aa81）里的包内可见类。
 *
 * <p>upstream: cpw.mods.modlauncher.TransformationServicesHandler（modlauncher 10.0.9）——发现并驱动
 * {@code ITransformationService} 的整条服务链（初始化、扫描、建 TransformingClassLoader、收扫描结果）。
 * 公开面只有构造器与 {@code triggerScanCompletion(IModuleLayerManager)}。
 *
 * <p>本类<b>手写</b>：构造器持有 {@link TransformStore} 与 {@link ModuleLayerHandler} 两个协作者，
 * 生成器写不出这种"接两个已有对象"的构造体。
 *
 * <p>已实现：无（整类是调度器，没有可独立成立的成员）。
 * 未实现：构造器与 {@code triggerScanCompletion} —— 抛 {@code UnsupportedOperationException}
 * （码 {@code SHIM_MEMBER_UNIMPLEMENTED}）。返回空列表会让调用方以为"没有任何服务要收尾"。
 */
class TransformationServicesHandler {

    TransformationServicesHandler(TransformStore transformStore, ModuleLayerHandler layerHandler) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 本成员语义未实现 cpw.mods.modlauncher.TransformationServicesHandler#<init>(Lcpw/mods/modlauncher/TransformStore;Lcpw/mods/modlauncher/ModuleLayerHandler;)V");
    }

    public java.util.List<cpw.mods.modlauncher.api.ITransformationService.Resource> triggerScanCompletion(
            cpw.mods.modlauncher.api.IModuleLayerManager moduleLayerManager) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 本成员语义未实现 cpw.mods.modlauncher.TransformationServicesHandler#triggerScanCompletion(Lcpw/mods/modlauncher/api/IModuleLayerManager;)Ljava/util/List;");
    }
}
