// 本文件由 tools/shim-gen 从上游字节生成后**手写补入**了本类剩余成员（生成器打不动的形态：
// record/嵌套记录、父类构造器要实参、嵌套枚举隐式成员、上游签名缺类型）。补入的成员各自在 javadoc 里
// 写明 upstream: 与「已实现 / 未实现」。重新生成会覆盖本文件——改动请同时改 tools/shim-gen 的输入。
package cpw.mods.modlauncher.util;

/**
 * <p>upstream: 上游坐标见下一行；本文件在生成后被手写补入成员，逐条见各成员 javadoc。
 * 上游 cpw.mods:modlauncher:10.0.9（sha256=a9b3dcde1434d02702a251ef1d0671dbc90250b349778e1c27151d86c2a4aa81）里的类型，按上游字节生成。
 *
 * <p>本类<b>没有</b>实现上游语义：声明的是上游签名，方法体一律抛 {@code UnsupportedOperationException}
 * （码 {@code SHIM_MEMBER_UNIMPLEMENTED}）。要给它真语义，改生成器的输入，不要改本文件。
 */
public final class ServiceLoaderUtils {
    public ServiceLoaderUtils() {
        super();
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 cpw.mods.modlauncher.util.ServiceLoaderUtils#<init>()V");
    }

    /**
     * 上游公开静态成员：{@code META-INF/services/} 下的服务文件名。
     *
     * <p>upstream: cpw.mods.modlauncher.util.ServiceLoaderUtils#fileNameFor(Ljava/lang/Class;)Ljava/lang/String;
     *
     * <p>已实现：{@code "META-INF/services/" + 全限定名}——这就是 {@code ServiceLoader} 规范那条路径。
     */
    public static java.lang.String fileNameFor(java.lang.Class<?> service) {
        return "META-INF/services/" + service.getName();
    }

    /**
     * 上游公开静态成员：把服务发现流暴露出来，坏条目交给 {@code errorHandler}。
     *
     * <p>upstream: cpw.mods.modlauncher.util.ServiceLoaderUtils#streamServiceLoader(Ljava/util/function/Supplier;Ljava/util/function/Consumer;)Ljava/util/stream/Stream;
     *
     * <p>未实现：抛（码 {@code SHIM_MEMBER_UNIMPLEMENTED}）——上游逐条捞 {@code ServiceConfigurationError}，
     * 照抄一半会让坏条目静默消失。
     */
    public static <T> java.util.stream.Stream<T> streamServiceLoader(
            java.util.function.Supplier<java.util.ServiceLoader<T>> supplier,
            java.util.function.Consumer<java.util.ServiceConfigurationError> errorHandler) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 本成员语义未实现 cpw.mods.modlauncher.util.ServiceLoaderUtils#streamServiceLoader(Ljava/util/function/Supplier;Ljava/util/function/Consumer;)Ljava/util/stream/Stream;");
    }

    /**
     * 上游公开静态成员：同上，给定已建好的 {@code ServiceLoader}。
     *
     * <p>upstream: cpw.mods.modlauncher.util.ServiceLoaderUtils#streamWithErrorHandling(Ljava/util/ServiceLoader;Ljava/util/function/Consumer;)Ljava/util/stream/Stream;
     */
    public static <T> java.util.stream.Stream<T> streamWithErrorHandling(java.util.ServiceLoader<T> loader,
            java.util.function.Consumer<java.util.ServiceConfigurationError> errorHandler) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 本成员语义未实现 cpw.mods.modlauncher.util.ServiceLoaderUtils#streamWithErrorHandling(Ljava/util/ServiceLoader;Ljava/util/function/Consumer;)Ljava/util/stream/Stream;");
    }
}
