package dev.unimute.inject.at;

/**
 * Access Transformer 的**输入布局常量**：制品里配置的位置、随加载器发布的 Forge widening 集、
 * 嵌套 jar 的前缀。**一处写、两处读**。
 *
 * <h2>为什么抽出来</h2>
 *
 * <p>这五个常量此前在 {@code inject.at.AccessTransformerEngine} 与 {@code host.AccessTransformers}
 * 里各写一份，值逐字相同、注释各写一套。两处描述的是同一件外部事实（模组把 AT 放在哪、我们把
 * Forge widening 集放在哪），所以它们只能有一处定义：任一处在下次改动里单独变一下，
 * 症状是「同一个模组在两套引擎里看到不同的规则集」，而两边日志都正常。
 *
 * <p><b>本类只放布局，不放判据</b>：什么时候读、读到什么算失败，仍归各自的引擎。
 */
public final class AccessTransformerLayout {

    /** 配置文件在制品里的位置（JiJ 嵌套 jar 各自同名的一份也算）。 */
    public static final String CONFIG = "META-INF/accesstransformer.cfg";

    /** 随加载器发布的 Forge widening 清单（classpath 资源）：一行一个文件名，{@code #} 开头是注释。 */
    public static final String BUNDLED_INDEX = "dev/unimute/host/at/index.txt";

    /** 那份清单里的文件名相对这个目录。 */
    public static final String BUNDLED_DIR = "dev/unimute/host/at/";

    /** 嵌套 jar 在制品里的前缀（Forge/NeoForge 的 JiJ 形态）。 */
    public static final String NESTED_PREFIX = "META-INF/jarjar/";

    /** 制品条目以它结尾的才算一个可解开的嵌套 jar。 */
    public static final String JAR_SUFFIX = ".jar";

    private AccessTransformerLayout() {
    }
}
