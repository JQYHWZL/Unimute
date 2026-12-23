package cpw.mods.cl;

/**
 * 上游 {@code cpw.mods:securejarhandler:2.1.10}（sha256=7ec9207f47bc8847a16566b9a3b4ced8d073c49592897eb30ce2aaf643fdfcab）的公开类。
 *
 * <p>upstream: cpw.mods.cl.ModularURLHandler（securejarhandler 2.1.10）——按上游字节核对签名与行为。
 *
 * <p>本类<b>手写</b>，因为生成器打不动两处上游形态：内部类 {@code FunctionURLConnection} 的父类型
 * {@code java.net.URLConnection} 只有带 {@code URL} 的构造器（生成器写的是无参 {@code super()}），
 * 以及 {@code <clinit>} 里的 {@code INSTANCE} 字段（生成器不还原静态初始化）。
 *
 * <p>已实现：{@code INSTANCE}、{@code createURLStreamHandler}（按 {@code handlers} 表查，未注册返回 null ——
 * 这是 {@code URLStreamHandlerFactory} 的上游约定）、{@code initFrom}（{@code ServiceLoader} 扫层内
 * {@code IURLProvider}，null 层表示"没有可用的 provider 表"）、{@code FunctionURLStreamHandler} 与
 * {@code FunctionURLConnection} 的全部上游成员。
 * 未实现：无。
 */
public class ModularURLHandler implements java.net.URLStreamHandlerFactory {
    public static final ModularURLHandler INSTANCE = new ModularURLHandler();

    private java.util.Map<String, IURLProvider> handlers;

    public ModularURLHandler() {
    }

    public static void initFrom(java.lang.ModuleLayer layer) {
        if (layer == null) {
            INSTANCE.handlers = null;
            return;
        }
        INSTANCE.handlers = java.util.ServiceLoader.load(layer, IURLProvider.class).stream()
                .map(java.util.ServiceLoader.Provider::get)
                .collect(java.util.stream.Collectors.toMap(IURLProvider::protocol,
                        java.util.function.Function.identity()));
    }

    /**
     * 上游 {@code URLStreamHandlerFactory#createURLStreamHandler}：**未知协议返回 {@code null} 是契约本身**
     * （{@code new URL(...)} 只在工厂答 {@code null} 时才回落到 JDK 自带的处理器）。
     *
     * <p>所以这里没有「读到 null 就退出」的分支：provider 表与协议查表都折成 {@code Optional}，
     * 两个「没有」由同一句 {@code orElse} 表达。不抛码——对未知协议抛异常会让每一次
     * {@code new URL("http://…")} 都失败，那是把「我们不管这个协议」演成「整个 URL 解析坏了」。
     */
    public java.net.URLStreamHandler createURLStreamHandler(String protocol) {
        java.util.Map<String, IURLProvider> current = handlers;
        return current == null
                ? null
                : java.util.Optional.ofNullable(current.get(protocol))
                        .<java.net.URLStreamHandler>map(FunctionURLStreamHandler::new)
                        .orElse(null);
    }

    static class FunctionURLConnection extends java.net.URLConnection {
        private final IURLProvider provider;

        protected FunctionURLConnection(java.net.URL url, IURLProvider provider) {
            super(url);
            this.provider = provider;
        }

        public void connect() {
        }

        public java.io.InputStream getInputStream() throws java.io.IOException {
            try {
                return (java.io.InputStream) provider.inputStreamFunction().apply(url);
            } catch (java.io.UncheckedIOException failure) {
                throw failure.getCause();
            }
        }
    }

    static class FunctionURLStreamHandler extends java.net.URLStreamHandler {
        private final IURLProvider iurlProvider;

        public FunctionURLStreamHandler(IURLProvider iurlProvider) {
            this.iurlProvider = iurlProvider;
        }

        protected java.net.URLConnection openConnection(java.net.URL url) {
            return new FunctionURLConnection(url, iurlProvider);
        }
    }

    public interface IURLProvider {
        java.util.function.Function inputStreamFunction();

        java.lang.String protocol();
    }
}
