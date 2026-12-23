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
public class TransformingClassLoader extends cpw.mods.cl.ModuleClassLoader {
    public java.lang.Class getLoadedClass(java.lang.String a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 cpw.mods.modlauncher.TransformingClassLoader#getLoadedClass(Ljava/lang/String;)Ljava/lang/Class;");
    }
    protected byte[] maybeTransformClassBytes(byte[] a0, java.lang.String a1, java.lang.String a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 cpw.mods.modlauncher.TransformingClassLoader#maybeTransformClassBytes([BLjava/lang/String;Ljava/lang/String;)[B");
    }

    /**
     * 上游构造器：{@code (变换台账, launch plugin 处理器, 模块层处理器)}。
     *
     * <p>upstream: cpw.mods.modlauncher.TransformingClassLoader#&lt;init&gt;(Lcpw/mods/modlauncher/TransformStore;Lcpw/mods/modlauncher/LaunchPluginHandler;Lcpw/mods/modlauncher/ModuleLayerHandler;)V
     *
     * <p>未实现：父类 {@link cpw.mods.cl.ModuleClassLoader} 的构造器本身带码抛，实例建不出来；
     * 这里补的是上游描述符（缺它整包编不过，{@code LaunchServiceHandler#launch} 的签名要它）。
     */
    public TransformingClassLoader(TransformStore transformStore, LaunchPluginHandler pluginHandler,
            ModuleLayerHandler layerHandler) {
        super("TransformingClassLoader", null, java.util.List.of());
    }
}
