package cpw.mods.modlauncher;

/**
 * 上游 {@code cpw.mods:modlauncher:10.0.9}（sha256=a9b3dcde1434d02702a251ef1d0671dbc90250b349778e1c27151d86c2a4aa81）里的包内可见 record。
 *
 * <p>upstream: cpw.mods.modlauncher.LaunchServiceHandlerDecorator（modlauncher 10.0.9）——包一个
 * {@code ILaunchHandlerService}，把 {@code launch} 与 {@code configureTransformationClassLoaderBuilder} 转给它。
 *
 * <p>本类<b>手写</b>：record 型（生成器不还原 record 分量）且两个成员都要真委派。
 *
 * <p>已实现：record 分量与访问器 {@code service()}；{@code launch}/{@code configureTransformationClassLoaderBuilder}
 * 是对上游两个同名调用的直接委派（上游字节码就是取 {@code service} 再 invokeinterface）。
 * 未实现：无。
 */
record LaunchServiceHandlerDecorator(cpw.mods.modlauncher.api.ILaunchHandlerService service) {

    public void launch(String[] arguments, ModuleLayer gameLayer) {
        service.launchService(arguments, gameLayer);
    }

    public void configureTransformationClassLoaderBuilder(
            cpw.mods.modlauncher.api.ITransformingClassLoaderBuilder builder) {
        service.configureTransformationClassLoader(builder);
    }
}
