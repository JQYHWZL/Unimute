// 本文件由 tools/shim-gen 从上游字节生成后**手写补入**了本类剩余成员（生成器打不动的形态：
// record/嵌套记录、父类构造器要实参、嵌套枚举隐式成员、上游签名缺类型）。补入的成员各自在 javadoc 里
// 写明 upstream: 与「已实现 / 未实现」。重新生成会覆盖本文件——改动请同时改 tools/shim-gen 的输入。
package cpw.mods.modlauncher;

/**
 * <p>upstream: 上游坐标见下一行；本文件在生成后被手写补入成员，逐条见各成员 javadoc。
 * 上游 cpw.mods:modlauncher:10.0.9（sha256=a9b3dcde1434d02702a251ef1d0671dbc90250b349778e1c27151d86c2a4aa81）里的类型，按上游字节生成。
 *
 * <p>本类<b>没有</b>实现上游语义：声明的是上游签名，方法体一律抛 {@code UnsupportedOperationException}
 * （码 {@code SHIM_MEMBER_UNIMPLEMENTED}）。要给它真语义，改生成器的输入，不要改本文件。
 */
public class NameMappingServiceDecorator {
    public java.util.function.BiFunction function() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 cpw.mods.modlauncher.NameMappingServiceDecorator#function()Ljava/util/function/BiFunction;");
    }
    public NameMappingServiceDecorator(cpw.mods.modlauncher.api.INameMappingService a0) {
        super();
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 cpw.mods.modlauncher.NameMappingServiceDecorator#<init>(Lcpw/mods/modlauncher/api/INameMappingService;)V");
    }

    /**
     * 上游公开成员：这个映射服务是否认这个目标名。
     *
     * <p>upstream: cpw.mods.modlauncher.NameMappingServiceDecorator#validTarget(Ljava/lang/String;)Z
     *
     * <p>未实现：抛（码 {@code SHIM_MEMBER_UNIMPLEMENTED}）。答 false 等于替调用方断言"这个名字不归它管"。
     */
    public boolean validTarget(java.lang.String target) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 本成员语义未实现 cpw.mods.modlauncher.NameMappingServiceDecorator#validTarget(Ljava/lang/String;)Z");
    }

    /**
     * 上游公开成员：这个映射服务对外自称的名字。
     *
     * <p>upstream: cpw.mods.modlauncher.NameMappingServiceDecorator#understands()Ljava/lang/String;
     *
     * <p>未实现：抛（码 {@code SHIM_MEMBER_UNIMPLEMENTED}）。名字答错会让 {@code bindNamingServices} 绑错服务。
     */
    public java.lang.String understands() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 本成员语义未实现 cpw.mods.modlauncher.NameMappingServiceDecorator#understands()Ljava/lang/String;");
    }
}
