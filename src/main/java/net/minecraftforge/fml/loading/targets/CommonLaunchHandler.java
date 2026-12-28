package net.minecraftforge.fml.loading.targets;

/**
 * 上游 net.minecraftforge:fmlloader:1.20.1-47.4.28（sha256=9c26db7ee5ae50e0d3d493fe2f07dd4a10d61c1e678203af97986e45c269f414）里的类型，按上游字节生成。
 *
 * <p>本类<b>没有</b>实现上游语义：声明的是上游签名，方法体一律抛 {@code UnsupportedOperationException}
 * （码 {@code SHIM_MEMBER_UNIMPLEMENTED}）。要给它真语义，改生成器的输入，不要改本文件。
 */
public abstract class CommonLaunchHandler implements cpw.mods.modlauncher.api.ILaunchHandlerService {
    protected void clientService(java.lang.String[] a0, java.lang.ModuleLayer a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.targets.CommonLaunchHandler#clientService([Ljava/lang/String;Ljava/lang/ModuleLayer;)V");
    }
    public void configureTransformationClassLoader(cpw.mods.modlauncher.api.ITransformingClassLoaderBuilder a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.targets.CommonLaunchHandler#configureTransformationClassLoader(Lcpw/mods/modlauncher/api/ITransformingClassLoaderBuilder;)V");
    }
    protected void dataService(java.lang.String[] a0, java.lang.ModuleLayer a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.targets.CommonLaunchHandler#dataService([Ljava/lang/String;Ljava/lang/ModuleLayer;)V");
    }
    public abstract net.minecraftforge.api.distmarker.Dist getDist();
    protected final java.util.Map getModClasses() {
        String modClasses = java.util.Optional.ofNullable(System.getenv("MOD_CLASSES")).orElse("");
        record ExplodedModPath(String modid, java.nio.file.Path path) {
        }
        java.util.Map<String, java.util.List<java.nio.file.Path>> modClassPaths = java.util.Arrays.stream(
                        modClasses.split(java.io.File.pathSeparator))
                .map(inp -> inp.split("%%", 2))
                .map(splitString -> new ExplodedModPath(
                        splitString.length == 1 ? "defaultmodid" : splitString[0],
                        java.nio.file.Paths.get(splitString[splitString.length - 1])))
                .collect(java.util.stream.Collectors.groupingBy(ExplodedModPath::modid,
                        java.util.stream.Collectors.mapping(ExplodedModPath::path, java.util.stream.Collectors.toList())));
        return modClassPaths;
    }
    public abstract java.lang.String getNaming();
    public boolean isData() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.targets.CommonLaunchHandler#isData()Z");
    }
    public boolean isProduction() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.targets.CommonLaunchHandler#isProduction()Z");
    }
    public cpw.mods.modlauncher.api.ServiceRunner launchService(java.lang.String[] a0, java.lang.ModuleLayer a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.targets.CommonLaunchHandler#launchService([Ljava/lang/String;Ljava/lang/ModuleLayer;)Lcpw/mods/modlauncher/api/ServiceRunner;");
    }
    protected abstract cpw.mods.modlauncher.api.ServiceRunner makeService(java.lang.String[] a0, java.lang.ModuleLayer a1);
    protected void runTarget(java.lang.String a0, java.lang.String[] a1, java.lang.ModuleLayer a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.targets.CommonLaunchHandler#runTarget(Ljava/lang/String;[Ljava/lang/String;Ljava/lang/ModuleLayer;)V");
    }
    protected void serverService(java.lang.String[] a0, java.lang.ModuleLayer a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.targets.CommonLaunchHandler#serverService([Ljava/lang/String;Ljava/lang/ModuleLayer;)V");
    }
    public CommonLaunchHandler() {
        super();
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.targets.CommonLaunchHandler#<init>()V");
    }

    /**
     * 上游 {@code CommonLaunchHandler.LocatedPaths}（record）：启动路径定位结果（MC 路径 + 过滤谓词 +
     * 模组路径分组 + 其它制品）。纯数据。
     */
    public record LocatedPaths(java.util.List<java.nio.file.Path> minecraftPaths,
            java.util.function.BiPredicate<String, String> minecraftFilter,
            java.util.List<java.util.List<java.nio.file.Path>> otherModPaths,
            java.util.List<java.nio.file.Path> otherArtifacts) {
    }
    // region generated by tools/shim-gen from net.minecraftforge:fmlloader:1.20.1-47.4.28 sha256=9c26db7ee5ae50e0d3d493fe2f07dd4a10d61c1e678203af97986e45c269f414；不要手改，改请改生成器
    protected static final org.slf4j.Logger LOGGER = null;
    public abstract net.minecraftforge.fml.loading.targets.CommonLaunchHandler.LocatedPaths getMinecraftPaths();
    // endregion generated by tools/shim-gen
    // region forge1211gen net/minecraftforge/fml/loading/targets/CommonLaunchHandler
    public java.lang.String name() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.targets.CommonLaunchHandler#name()Ljava/lang/String;");
    }
    // endregion forge1211gen
public static class LaunchType {
    public boolean data() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.targets.CommonLaunchHandler.LaunchType#data()Z");
    }
    public net.minecraftforge.api.distmarker.Dist dist() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.targets.CommonLaunchHandler.LaunchType#dist()Lnet/minecraftforge/api/distmarker/Dist;");
    }
    public boolean equals(java.lang.Object a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.targets.CommonLaunchHandler.LaunchType#equals(Ljava/lang/Object;)Z");
    }
    public int hashCode() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.targets.CommonLaunchHandler.LaunchType#hashCode()I");
    }
    public java.lang.String main() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.targets.CommonLaunchHandler.LaunchType#main()Ljava/lang/String;");
    }
    public java.lang.String module() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.targets.CommonLaunchHandler.LaunchType#module()Ljava/lang/String;");
    }
    public java.lang.String name() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.targets.CommonLaunchHandler.LaunchType#name()Ljava/lang/String;");
    }
    public java.lang.String toString() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.targets.CommonLaunchHandler.LaunchType#toString()Ljava/lang/String;");
    }
}
}
