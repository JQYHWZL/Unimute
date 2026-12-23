// 本文件由 tools/shim-gen 从上游字节生成后**手写补入**了本类剩余成员（生成器打不动的形态：
// record/嵌套记录、父类构造器要实参、嵌套枚举隐式成员、上游签名缺类型）。补入的成员各自在 javadoc 里
// 写明 upstream: 与「已实现 / 未实现」。重新生成会覆盖本文件——改动请同时改 tools/shim-gen 的输入。
package cpw.mods.bootstraplauncher;

/**
 * <p>upstream: 上游坐标见下一行；本文件在生成后被手写补入成员，逐条见各成员 javadoc。
 * 上游 cpw.mods:bootstraplauncher:1.1.2（sha256=853b61fd165caf4103b5b969afbc5b2b037abc310ed644518cd967b50d5189a4）里的类型，按上游字节生成。
 *
 * <p>本类<b>没有</b>实现上游语义：声明的是上游签名，方法体一律抛 {@code UnsupportedOperationException}
 * （码 {@code SHIM_MEMBER_UNIMPLEMENTED}）。要给它真语义，改生成器的输入，不要改本文件。
 */
public class BootstrapLauncher {
    public static void main(java.lang.String[] a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 cpw.mods.bootstraplauncher.BootstrapLauncher#main([Ljava/lang/String;)V");
    }
    public BootstrapLauncher() {
        super();
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 cpw.mods.bootstraplauncher.BootstrapLauncher#<init>()V");
    }

    /**
     * 上游 {@code BootstrapLauncher$PackageTracker}：判断"某个包是否在给定路径集里"的断言。
     *
     * <p>upstream: cpw.mods.bootstraplauncher.BootstrapLauncher$PackageTracker
     * （record {@code (Set<String> packages, Path... paths)} implements {@code BiPredicate<String,String>}）
     *
     * <p>已实现：record 分量与访问器（javac 生成，与上游形态一致）。
     * 未实现：{@code test(String, String)} —— 抛 {@code UnsupportedOperationException}
     * （码 {@code SHIM_MEMBER_UNIMPLEMENTED}）：答 false 会静默改变类归属判断。
     */
    record PackageTracker(java.util.Set<java.lang.String> packages, java.nio.file.Path[] paths)
            implements java.util.function.BiPredicate<java.lang.String, java.lang.String> {

        public boolean test(java.lang.String pkg, java.lang.String className) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 本成员语义未实现 cpw.mods.bootstraplauncher.BootstrapLauncher$PackageTracker#test(Ljava/lang/String;Ljava/lang/String;)Z");
        }
    }
}
