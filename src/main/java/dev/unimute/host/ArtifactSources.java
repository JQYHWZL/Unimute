package dev.unimute.host;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;

/**
 * 一件制品的**可读源**：顶层 jar，以及顺 {@code !/} 下钻的嵌套层。
 *
 * <h2>为什么需要它</h2>
 *
 * <p>转换层给嵌套制品发的是**复合名**：{@code create-…jar!/META-INF/jarjar/Ponder-Forge-…jar}。
 * 这是 L2 有意的设计（证据与拒绝记录要指得准），而宿主侧四处都拿
 * {@code Map<String, Path>} 直接 {@code get(fileName)}，于是**每一种合法的 JiJ 嵌套制品都查不到路径**——
 * 真实事故：Create 的 {@code Ponder} 让整次启动被 {@code INTERNAL_DEFECT} 拒掉，而那不是我写的错。
 *
 * <p>所以这里只做一件事：**给定复合名，能读出它里的条目**。嵌套层递归（JiJ 里还能再套），
 * 分割就用现成的 {@code !/}，不另发明一种。读不出来时返回空，由调用方记缺口——
 * 「我们没实现嵌套读取」不该升级成「加载器自身缺陷」并终止全部加载。
 *
 * <h2>内存形态（2026-12-31）</h2>
 *
 * <p>此前 {@code resolve} 每次都把整个顶层 jar 读成 {@code byte[]} 并留在 {@code layers} 里：
 * create-fabric 一件就是 32 MiB，而它的 16 个 JiJ 内嵌模块每个人各重读一遍整只外层 jar，
 * 峰值再叠上 {@code classes()} 每次重建的全量类表（同一件制品在装配期就被调了两次）。
 * 现在路径模式的源只保留「顶层路径 + 嵌套层条目名」，不再常驻任何整 jar 字节：
 *
 * <ul>
 *   <li>顶层 jar 的 {@link Source#classes()} 直接从文件流式解压；嵌套层只读取链上那几条 jar 条目；</li>
 *   <li>{@link Source#classes()} 按源实例缓存（同一件制品重复调用不再重建第二份全量类表）；</li>
 *   <li>{@link Source#bytesOf(String)} 对已建类表的叶子直接类命中内存表，其余条目按层按需读。</li>
 * </ul>
 *
 * <p>保留 {@code new Source(String, List<byte[]>)} 的内存层构造：测试与旧调用方直接喂字节时语义不变。
 */
public final class ArtifactSources {

    /** L2 发的复合名里的嵌套分隔符（与 {@code convert/SourceJar} 同一个）。 */
    static final String NESTED_SEPARATOR = "!/";

    /** 嵌套层数上限：防止恶意制品用嵌套套嵌套把读取变成无限循环。 */
    private static final int MAX_DEPTH = 4;

    private static final String CLASS_SUFFIX = ".class";

    private static final String JAR_SUFFIX = ".jar";

    private ArtifactSources() {}

    /** 复合名里的顶层文件名：{@code a.jar!/b.jar} → {@code a.jar}。 */
    static String outerFileName(String artifactName) {
        int cut = artifactName.indexOf(NESTED_SEPARATOR);
        return cut < 0 ? artifactName : artifactName.substring(0, cut);
    }

    /** 顶层 jar 的路径；查不到返回空（由调用方记缺口，不抛）。 */
    public static Optional<Path> outerPath(Map<String, Path> jarsByFileName, String artifactName) {
        // 公开的唯一理由：装配期（host/InjectionWiring）与计划期（inject/PluginMixinGate）都要把
        // 「插件在哪个 jar 里」定出来，两处必须共用这一份「复合名收敛到顶层 jar」的规则——分叉时
        // 计划期直接 get 复合名永远拿不到路径，与装配期各走一条路。
        return Optional.ofNullable(jarsByFileName.get(outerFileName(artifactName)));
    }

    /**
     * 一件制品（含嵌套 jar）里全部类字节（内部名 → 字节）；顶层 jar 不在或读不出来时返回空。
     *
     * <p>公开给计划期（inject/PluginMixinGate）用：插件类可能在嵌套 jar 里（fabric-api 的
     * IndigoMixinConfigPlugin 就在 META-INF/jars/fabric-renderer-indigo-…jar 内），只给顶层 jar URL 打不开。
     * 与装配期 InjectionWiring 用的是同一份 {@link Source#classes()}，不在另一处再造一个读法。
     */
    public static Optional<Map<String, byte[]>> classesOf(Map<String, Path> jarsByFileName, String artifactName) {
        return resolve(jarsByFileName, artifactName).map(Source::classes);
    }

    /**
     * 与一件嵌套制品**同一个外层 jar** 的全部类字节（外层 jar 顶层 + 它内嵌的全部嵌套 jar）；
     * 制品本身就是顶层 jar 时返回空表（没有兄弟层）。
     *
     * <p>为什么要跨兄弟嵌套 jar：Fabric 的 JiJ 里同一个外层制品的内嵌模组共用一个模组空间——
     * c2me 的每个子模块（{@code c2me-opts-math} 等）自己的 mixin 配置写的是
     * {@code plugin: com.ishland.c2me.base.common.ModuleMixinPlugin}，而那个基类住在**兄弟**
     * 嵌套 jar {@code c2me-base-…jar} 里。只给当前那一层的类，插件类加载器就抛
     * ClassNotFoundException（实测 57 条 {@code MIXIN_PLUGIN_UNRESOLVED}）。
     *
     * <p>这张表**只在插件类装载期间**可见（见 {@code MixinPluginHost}）：平时也让它可解析的话，
     * 运行期模组类的定义权会在早期加载器那里被抢走（botania 的
     * {@code DefaultAttributeRegistryAccessor} 会以未改写的方法体被提前定义，入口点里撞
     * {@code AssertionError: mixin dummy}）。
     */
    public static Map<String, byte[]> outerJarClasses(Map<String, Path> jarsByFileName, String artifactName) {
        String outer = outerFileName(artifactName);
        if (outer.equals(artifactName)) {
            return Map.of();
        }
        return classesOf(jarsByFileName, outer).orElse(Map.of());
    }

    /**
     * 一件制品（含嵌套 jar，内层优先）里的单个条目字节，例如 {@code fabric.mod.json}。
     *
     * <p>元数据查询（{@code FabricModIndex} 的 {@code custom} 段）必须读**这一件自己那一层**的描述符：
     * fabric-api 的嵌套子模组（fabric-renderer-indigo 等）的 custom 值写在自己的嵌套 jar 里，读外层会读错人。
     */
    public static Optional<byte[]> entryOf(Map<String, Path> jarsByFileName, String artifactName, String entryPath) {
        return resolve(jarsByFileName, artifactName).flatMap(source -> source.bytesOf(entryPath));
    }

    /**
     * \u89e3\u6790\u4e00\u4ef6\u5236\u54c1\uff08\u542b\u5d4c\u5957\u5c42\uff09\u3002
     *
     * @param jarsByFileName \u9876\u5c42\u6587\u4ef6\u540d \u2192 \u8def\u5f84
     * @param artifactName UMIR \u58f0\u660e\u7684\u5236\u54c1\u540d\uff08\u53ef\u80fd\u662f\u590d\u5408\u540d\uff09
     * @return \u53ef\u8bfb\u6e90\uff1b\u9876\u5c42 jar \u4e0d\u5728\u3001\u6216\u5d4c\u5957\u5c42\u8bfb\u4e0d\u51fa\u6765\u65f6\u4e3a\u7a7a
     */
    /**
     * 读不出来时的唯一出口：**打一行带码的缺口再返回空**，绝不静默。
     *
     * <p>为什么不能只 {@code return Optional.empty()}：那条守卫会让
     * 「我们拿不到这件的字节」在日志里一个字都不出现，
     * 而那个形态与「这件制品里本来就没有声明」长得一模一样。
     *
     * @param artifactName UMIR 声明的制品名（可能是 {@code a.jar!/b.jar} 复合名）
     * @param detail 具体是哪一层、为什么读不出来
     */
    private static Optional<Source> requirePresent(String artifactName, String detail) {
        HostJournal.out().println(InjectionWiring.ARTIFACT_UNRESOLVED + " artifact=" + artifactName + "：" + detail);
        return Optional.empty();
    }

    static Optional<Source> resolve(Map<String, Path> jarsByFileName, String artifactName) {
        Optional<Path> outer = outerPath(jarsByFileName, artifactName);
        boolean scanned = false;
        if (outer.isEmpty()) {
            // 复合名里的外层 jar 不在表里时按条目反查：JiJ 的内层 jar 一定躺在某个外层 jar 的
            // META-INF/jars/ 或 META-INF/jarjar/ 下，这两个前缀是整个生态的两种写法，都要扫。
            outer = findOuterContaining(jarsByFileName, artifactName, artifactName);
            scanned = outer.isPresent();
        }
        if (outer.isEmpty()) {
            return requirePresent(artifactName, "顶层 jar 不在路径表里（按文件名与 META-INF/jars|jarjar 两种前缀各扫过一遍）");
        }
        Path topPath = outer.get();
        try (InputStream readable = Files.newInputStream(topPath)) {
            readable.read();
        } catch (IOException unreadable) {
            return requirePresent(artifactName, "顶层 jar 读不出来: " + unreadable.getMessage());
        }
        if (scanned) {
            // 自证行：这一件的路径是**扫出来的**，不是调用方给的。没有这一行时「嵌套件能读」与
            // 「调用方偷偷补了表」在日志里分不开，而后者正是我们要消掉的形态。
            HostJournal.out().println("nested-outer-resolved artifact=" + artifactName
                    + " outer=" + topPath.getFileName());
        }
        List<String> nestedEntries = new ArrayList<>();
        String rest = artifactName.substring(outerFileName(artifactName).length());
        int depth = 1;
        while (rest.startsWith(NESTED_SEPARATOR)) {
            rest = rest.substring(NESTED_SEPARATOR.length());
            int cut = rest.indexOf(NESTED_SEPARATOR);
            String entry = cut < 0 ? rest : rest.substring(0, cut);
            rest = cut < 0 ? "" : rest.substring(cut);
            // 与旧读取路径同一顺序：先看这一条是否存在于上一层（会读链上中间层），再判深度上限。
            boolean present = nestedEntryExists(topPath, nestedEntries, entry);
            if (depth > MAX_DEPTH || !present) {
                return requirePresent(artifactName, "嵌套层读不出来: "
                        + entry + " depth=" + depth + " maxDepth=" + MAX_DEPTH);
            }
            nestedEntries.add(entry);
            depth++;
        }
        return Optional.of(new Source(artifactName, topPath, nestedEntries));
    }

    /**
     * 一条嵌套条目在「顶层路径 + 已确认的父层条目链」里的存在性。
     *
     * <p>第一层只查中央目录（{@code ZipFile.getEntry}，不读整个 jar）；更深的层才读链上的父 jar 字节。
     * 读不出来按 IOException 语义抛出（不折成「不存在」）。
     */
    private static boolean nestedEntryExists(Path topPath, List<String> parentEntries, String entry) {
        if (parentEntries.isEmpty()) {
            try (ZipFile zip = new ZipFile(topPath.toFile())) {
                return zip.getEntry(entry) != null;
            } catch (IOException unreadable) {
                throw new IllegalStateException("反查 " + topPath.getFileName() + " 的嵌套条目 " + entry
                        + " 读不出来: " + unreadable, unreadable);
            }
        }
        try {
            byte[] parent = loadLayerBytes(topPath, parentEntries, parentEntries.size());
            try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(parent))) {
                for (ZipEntry candidate = zip.getNextEntry(); candidate != null; candidate = zip.getNextEntry()) {
                    if (!candidate.isDirectory() && entry.equals(candidate.getName())) {
                        return true;
                    }
                }
                return false;
            }
        } catch (IOException unreadable) {
            throw new IllegalStateException("从制品字节里读条目失败: " + entry + " → " + unreadable, unreadable);
        }
    }

    /** 读第 {@code layer} 层（1 起，0 是顶层文件）的 jar 字节；不缓存版本，供解析期校验用。 */
    private static byte[] loadLayerBytes(Path topPath, List<String> entries, int layer) throws IOException {
        if (layer == 1) {
            return readTopEntryBytes(topPath, entries.get(0));
        }
        byte[] parent = loadLayerBytes(topPath, entries, layer - 1);
        return readNestedEntryBytes(parent, entries.get(layer - 1));
    }

    private static byte[] readTopEntryBytes(Path topPath, String entryName) throws IOException {
        try (ZipFile zip = new ZipFile(topPath.toFile())) {
            ZipEntry entry = zip.getEntry(entryName);
            if (entry == null) {
                throw new IllegalStateException("制品 " + topPath.getFileName() + " 里没有嵌套层条目: " + entryName);
            }
            try (InputStream in = zip.getInputStream(entry)) {
                return in.readAllBytes();
            }
        }
    }

    private static byte[] readNestedEntryBytes(byte[] containerBytes, String entryName) {
        return readEntry(containerBytes, entryName)
                .orElseThrow(() -> new IllegalStateException("嵌套容器里没有条目: " + entryName));
    }

    /**
     * 一件制品的层链：第 0 层是顶层 jar，之后每一层是上一层里的嵌套 jar。
     */
    private static Optional<Path> findOuterContaining(Map<String, Path> jarsByFileName, String artifactName,
            String forLog) {
        int cut = artifactName.lastIndexOf(NESTED_SEPARATOR);
        if (cut < 0) {
            return Optional.empty();
        }
        String leaf = artifactName.substring(cut + NESTED_SEPARATOR.length());
        List<String> candidates = List.of("META-INF/jars/" + leaf, "META-INF/jarjar/" + leaf);
        // 「扫过但读不出来」的外层 jar 单独记录：有这种 jar 在，我们就**不能**说「哪儿都没有」。
        for (Path jar : new java.util.TreeMap<>(jarsByFileName).values()) {
            for (String entry : candidates) {
                if (containsEntry(jar, entry, forLog)) {
                    return Optional.of(jar);
                }
            }
        }
        HostJournal.out().println(InjectionWiring.ARTIFACT_UNRESOLVED + " nested-outer-scan-miss artifact=" + forLog
                + "：按 META-INF/jars|jarjar 两种前缀扫过全部 " + jarsByFileName.size() + " 个顶层 jar，都没有 " + leaf);
        return Optional.empty();
    }

    /**
     * 外层 jar 里有没有这个条目。
     *
     * <p>读不出来时**抛**而不是当「没有」：把「我们没读到」折成「制品缺件」，就是拿自己的读取缺陷
     * 去给制品定罪。消息里点名 jar 与制品，调用方拿到的是带码的失败而不是一句「找不到」。
     */
    private static boolean containsEntry(Path jar, String entry, String forLog) {
        try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(jar.toFile())) {
            return zip.getEntry(entry) != null;
        } catch (IOException failed) {
            throw new IllegalStateException("HOST_OUTER_JAR_UNREADABLE: 反查 " + forLog + " 时 "
                    + jar.getFileName() + " 读不出来（" + failed + "）：读不了源就不能断言「哪儿都没有」", failed);
        }
    }

    /**
     * 一件制品的可读源：路径模式（{@link #resolve} 产出，顶层路径 + 嵌套条目链）或内存模式
     * （{@code new Source(String, List<byte[]>)}，测试/旧调用方直接给各层字节）。
     */
    static final class Source {

        private final String name;

        /** 内存模式下的各层 jar 字节；路径模式为空表（不再常驻整只 jar）。 */
        private final List<byte[]> layers;

        /** 路径模式：顶层 jar 文件；内存模式为空。 */
        private final Path topPath;

        /** 路径模式：从顶层往下每一层嵌套 jar 的条目名；空表即顶层制品本身。 */
        private final List<String> nestedEntries;

        /** 路径模式下按需物化并缓存的嵌套层字节（下标 = 层号 - 1；不含顶层文件的整包字节）。 */
        private final byte[][] nestedLayerBytes;

        /** 按源实例缓存的整份类表：同一声明重复调用 {@code classes()} 不再重建第二份全量字节表。 */
        private volatile Map<String, byte[]> cachedClasses;

        /** 叶子层直接类（与 {@code classes()} 同一次扫描产生，供 {@code bytesOf} 命中内存表）。 */
        private volatile Map<String, byte[]> cachedDirectClasses;

        Source(String name, List<byte[]> layers) {
            this.name = Objects.requireNonNull(name, "name");
            this.layers = List.copyOf(Objects.requireNonNull(layers, "layers"));
            if (this.layers.isEmpty()) {
                throw new IllegalArgumentException("一件制品至少要有一层: " + name);
            }
            this.topPath = null;
            this.nestedEntries = List.of();
            this.nestedLayerBytes = new byte[0][];
        }

        Source(String name, Path topPath, List<String> nestedEntries) {
            this.name = Objects.requireNonNull(name, "name");
            this.layers = List.of();
            this.topPath = Objects.requireNonNull(topPath, "topPath");
            this.nestedEntries = List.copyOf(nestedEntries);
            this.nestedLayerBytes = new byte[this.nestedEntries.size()][];
        }

        String name() {
            return name;
        }

        List<byte[]> layers() {
            return layers;
        }

        /**
         * 找一个条目：**先内层、后外层**。
         *
         * <p>顺序不能反：嵌套制品的类条目就在它自己那一层，而外层里可能有同名条目，
         * 先查外层会把字节错归给嵌套那一件。
         */
        Optional<byte[]> bytesOf(String entryPath) {
            if (topPath == null) {
                return bytesOfInMemoryLayers(entryPath);
            }
            Map<String, byte[]> direct = cachedDirectClasses;
            if (direct != null && entryPath.endsWith(CLASS_SUFFIX)) {
                String internal = entryPath.substring(0, entryPath.length() - CLASS_SUFFIX.length());
                byte[] hit = direct.get(internal);
                if (hit != null) {
                    return Optional.of(hit);
                }
            }
            for (int layer = nestedEntries.size(); layer >= 0; layer--) {
                Optional<byte[]> hit = readEntryInLayer(layer, entryPath);
                if (hit.isPresent()) {
                    return hit;
                }
            }
            return Optional.empty();
        }

        private Optional<byte[]> bytesOfInMemoryLayers(String entryPath) {
            for (int index = layers.size() - 1; index >= 0; index--) {
                Optional<byte[]> hit = readEntry(layers.get(index), entryPath);
                if (hit.isPresent()) {
                    return hit;
                }
            }
            return Optional.empty();
        }

        private Optional<byte[]> readEntryInLayer(int layer, String entryPath) {
            if (layer == 0) {
                try (ZipFile zip = new ZipFile(topPath.toFile())) {
                    return Optional.ofNullable(zip.getEntry(entryPath))
                            .filter(entry -> !entry.isDirectory())
                            .map(entry -> readZipEntry(zip, entry, entryPath));
                } catch (IOException unreadable) {
                    throw new IllegalStateException(
                            "从制品字节里读条目失败: " + entryPath + " → " + unreadable, unreadable);
                }
            }
            return readEntry(layerBytes(layer), entryPath);
        }

        /**
         * 这件的全部 {@code .class}（内部名 → 字节）：每一层都算，嵌套的 jar 里的类也算。
         *
         * <p>注册扫描与声明扫描读的就是它：只把路径塞对、字节读不出来，等于「扫了一个空制品」。
         */
        synchronized Map<String, byte[]> classes() {
            Map<String, byte[]> ready = cachedClasses;
            if (ready != null) {
                return ready;
            }
            // 只收**这件自己**那一层及它自带的嵌套 jar：
            // 把外层的类也算进来，一件嵌套制品的扫描结果就会包含整个外层模组的站点，
            // 那是把别人的声明记到它头上。
            Map<String, byte[]> all = new LinkedHashMap<>();
            Map<String, byte[]> direct = new LinkedHashMap<>();
            if (topPath == null) {
                collectClasses(layers.get(layers.size() - 1), all, direct, 0);
            } else if (nestedEntries.isEmpty()) {
                collectFromTopFile(all, direct);
            } else {
                collectClasses(layerBytes(nestedEntries.size()), all, direct, 0);
            }
            cachedDirectClasses = direct;
            cachedClasses = all;
            return all;
        }

        private void collectFromTopFile(Map<String, byte[]> all, Map<String, byte[]> direct) {
            try (InputStream raw = Files.newInputStream(topPath)) {
                collectClassesFromStream(raw, all, direct, 0);
            } catch (IOException unreadable) {
                throw new IllegalStateException("从制品字节里读类失败（读到第 0 层）: " + unreadable, unreadable);
            }
        }

        private synchronized byte[] layerBytes(int layer) {
            int slot = layer - 1;
            byte[] cached = nestedLayerBytes[slot];
            if (cached != null) {
                return cached;
            }
            try {
                byte[] loaded = layer == 1
                        ? readTopEntryBytes(topPath, nestedEntries.get(0))
                        : readNestedEntryBytes(layerBytes(layer - 1), nestedEntries.get(slot));
                nestedLayerBytes[slot] = loaded;
                return loaded;
            } catch (IOException unreadable) {
                throw new IllegalStateException("从制品字节里读嵌套层失败: " + nestedEntries.get(slot)
                        + " → " + unreadable, unreadable);
            }
        }
    }

    private static byte[] readZipEntry(ZipFile zip, ZipEntry entry, String entryPath) {
        try (InputStream in = zip.getInputStream(entry)) {
            return in.readAllBytes();
        } catch (IOException unreadable) {
            throw new IllegalStateException(
                    "从制品字节里读条目失败: " + entryPath + " → " + unreadable, unreadable);
        }
    }

    /** 从一个流里收集类，并递归进它自己带的嵌套 jar（内存里的 jar 字节或顶层文件流）。 */
    private static void collectClasses(byte[] jarBytes, Map<String, byte[]> into, Map<String, byte[]> direct, int depth) {
        collectClassesFromStream(new ByteArrayInputStream(jarBytes), into, direct, depth);
    }

    private static void collectClassesFromStream(
            InputStream source, Map<String, byte[]> into, Map<String, byte[]> direct, int depth) {
        try (ZipInputStream zip = new ZipInputStream(source)) {
            for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                if (entry.isDirectory()) {
                    continue;
                }
                String name = entry.getName();
                if (name.endsWith(CLASS_SUFFIX)) {
                    byte[] bytes = drain(zip);
                    String internal = name.substring(0, name.length() - CLASS_SUFFIX.length());
                    into.putIfAbsent(internal, bytes);
                    if (depth == 0) {
                        direct.putIfAbsent(internal, bytes);
                    }
                    continue;
                }
                if (name.endsWith(JAR_SUFFIX) && depth < MAX_DEPTH) {
                    collectClasses(drain(zip), into, direct, depth + 1);
                }
            }
        } catch (IOException unreadable) {
            throw new IllegalStateException("从制品字节里读类失败（读到第 " + depth + " 层）: " + unreadable, unreadable);
        }
    }

    /** 从一层 jar 字节里读一个条目；不存在返回空。 */
    private static Optional<byte[]> readEntry(byte[] jarBytes, String entryPath) {
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(jarBytes))) {
            for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                if (!entry.isDirectory() && entryPath.equals(entry.getName())) {
                    return Optional.of(drain(zip));
                }
            }
            return Optional.empty();
        } catch (IOException unreadable) {
            throw new IllegalStateException("从制品字节里读条目失败: " + entryPath + " → " + unreadable, unreadable);
        }
    }

    private static byte[] drain(InputStream stream) throws IOException {
        return stream.readAllBytes();
    }
}
