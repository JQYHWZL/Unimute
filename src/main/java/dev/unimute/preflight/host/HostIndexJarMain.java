package dev.unimute.preflight.host;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

/**
 * 命令行入口：{@code java -cp <classpath> dev.unimute.preflight.host.HostIndexJarMain
 * <client.jar> <mojmap|intermediary> <mapping-file> <out.jar>}。
 *
 * <p>{@code mapping-file} 按命名空间取格式：{@code mojmap} 读 Mojang 的 ProGuard 文本（{@code client.txt}），
 * {@code intermediary} 读 Fabric 的 Tiny v2（{@code .tiny} 或 {@code intermediary-<version>-v2.jar}）。
 * 打印源 jar 的类数、投影出的类数与产物 sha256。
 *
 * <p>可选的第五、六个参数 {@code --alias <文件>}：在按内容寻址产出之后，把**同一份字节**再写一份到该固定路径。
 * 固定名只有一个合法用途——冻结用例与验收脚本按这个名字读（{@code RealHostIndexTest}、语料 sweep）；
 * 所以它必须由**产出方在同一次生成里刷新**，并保证字节与按内容寻址那份逐字节相同（本入口写完立刻回读核对 sha）。
 * 「最新版」这种语义在产物上不合法：消费方读固定名时必须核对 {@code generator.class.sha256}，
 * 不匹配就是过期索引，拿它当基准会得出「模组声明不存在」的假缺口。
 *
 * <p>第四个参数给**目录**时按内容寻址命名（{@code <真客户端 jar 名>-<命名空间>-<最终字节 sha8>.jar}），
 * 这是推荐用法：固定文件名的产物只有内容没有版本，被多方重写时「我验的是哪一份」就说不清。
 *
 * <p><b>名字只由两个东西算出来：真客户端 jar 的名字（stem）与产物最终字节的 sha（sha8）。</b>
 * 并库时投影器的输入是一份随机命名的合成 jar，它只出现在内部——让它的名字进 stem，
 * 同一输入两次生成就会得到两个名字，内容寻址当场失效。同理，任何会改产物字节的步骤
 * （provenance 的映射身份、库清单、来源身份）都必须发生在算 sha 之前，否则名字与内容对不上。
 *
 * <p>退出码三档，与产品路同一套数：{@value #EXIT_PLANNED} 做完并产出；{@value #EXIT_USAGE} 命令行不成立
 * （参数不足、选项不成对、选项不认识、输入文件不在）——stdout 一行 {@code 码: 证据}、用法进 stderr；
 * 其余未捕获异常按环境故障让进程非零退出，栈里带着原因。**参数错不许以 1 结束**：1 是「拒绝了某个产物」，
 * 两者混在一处，CI 一挂就会被读成「索引生成拒绝了一批模组」。
 * 产物不是可运行宿主 jar，只作 {@link HostClassIndex} 的输入（见 {@link HostIndexJarBuilder}）。
 */
public final class HostIndexJarMain {

    /**
     * 参数错（调用方写错命令行）的退出码：与 {@code LoaderMain#EXIT_USAGE} 同一个数，**不与
     * {@code EXIT_REFUSED=1}、崩溃 3 撞**。
     *
     * <p>为什么必须分开：缺一个输入文件既不是「我们拒绝了某个产物」，也不是「我们崩了」。此前它抛未捕获的
     * {@code IllegalArgumentException}，退出码 1 与拒绝同数、stdout 又没有判决行——正好落进「exit=1 且无判决行
     * 就是没跑起来」那条判据的盲区里。CI 上这个 job 一挂，读日志的人会以为索引生成拒绝了一批模组。
     */
    public static final int EXIT_USAGE = 2;

    /**
     * 参数错的码名。进 stdout 的一行 {@code 码: 证据}，让「这个 job 为什么挂」一眼可判，而不是去读栈。
     *
     * <p>它不是拒绝码：拒绝码回答「哪个产物因为哪条条款被拒」，这条回答「命令行本身不成立」。
     * 所以它不登记进 {@code Refusals}——那张表按码聚合出的是「拒绝了多少件」，混进参数错会把分母判死。
     */
    public static final String USAGE_CODE = "HOST_INDEX_USAGE";
    /** 全部做完的退出码：与 {@code LoaderMain#EXIT_PLANNED} 同一个数。 */
    public static final int EXIT_PLANNED = 0;

    private static final String MOJMAP = "mojmap";
    private static final String INTERMEDIARY = "intermediary";
    private static final String ALIAS_FLAG = "--alias";
    private static final String EXTRA_FLAG = "--extra";
    /** 版本清单里的库 jar 列表（一行一个路径）：并进索引，并让产物自报「声明几条 / 并进几条」。 */
    private static final String LIBRARY_LIST_FLAG = "--library-list";
    /** 版本 json：库清单从它的 {@code libraries[]} 展开（按平台 rules 过滤），CI 用这一个而不是手写列表。 */
    private static final String LIBRARY_VERSION_JSON_FLAG = "--library-version-json";
    /** 库根的查找根（可重复）：版本 json 只给 maven 相对路径，这里提供根目录。 */
    private static final String LIBRARY_ROOT_FLAG = "--library-root";

    /**
     * 缺件时的处置：默认 {@code refuse}。
     *
     * <p>缺一件库就是索引少一整片类，而下游会把它们读成「这一版本来就没有」，转而去怪模组——
     * 那正是「跳过的东西变成产品输入」。所以默认拒绝产出；{@code tolerate} 是**显式**的宽松档，
     * 按缺件继续，但缺的每一条都进台账（{@code missing} 一档），coverage 因此说 INCOMPLETE。
     */
    private static final String MISSING_LIBRARIES_FLAG = "--missing-libraries";

    /** 库清单的机器可读台账：每行 {@code coordinate<TAB>status<TAB>reason<TAB>path}，status 三档见 {@link #readLibraryManifest}。 */
    private static final String LIBRARY_MANIFEST_FLAG = "--library-manifest";
    private static final String SRG_FLAG = "--srg";
    private static final String MOJMAP_FLAG = "--mojmap";
    private static final String ALIAS_FLAG_TSV = "--alias-table";
    private static final String YARN_FLAG = "--yarn-alias";
    private static final String SRG_INTERMEDIARY_FLAG = "--srg-intermediary";
    private static final String SHIM_FLAG = "--shim";

    private HostIndexJarMain() {}

    public static void main(String[] args) throws IOException {
        PrintStream out = new PrintStream(System.out, true, StandardCharsets.UTF_8);
        PrintStream err = new PrintStream(System.err, true, StandardCharsets.UTF_8);
        int code;
        try {
            code = run(args, out, err);
        } catch (LibraryPathUnresolved refused) {
            code = failWith(refused, out);
        }
        System.exit(code);
    }

    /**
     * 拒绝的结局：stdout 一行「码: 证据」+ 退出码 {@value #EXIT_REFUSED}。
     *
     * <p>判决行必须在 stdout：退出码 1 与「加载器崩溃」同数，只读退出码分不清这一次是拒绝还是崩了。
     * 方法名是静态检查认得的那一个（{@code failWith}）：拒绝是一等结局，不许在 catch 里只剩一句日志。
     */
    static int failWith(LibraryPathUnresolved refused, PrintStream out) {
        out.println("REFUSED " + LIBRARY_PATH_UNRESOLVED + ": " + refused.getMessage());
        out.flush();
        return EXIT_REFUSED;
    }

    /**
     * 输入里有一条库算不出来时的退出码：与 {@link #EXIT_PLANNED}、{@link #EXIT_USAGE} 分开。
     *
     * <p>同数于 {@code LoaderMain#EXIT_REFUSED}（1）：这一次生成本身被拒绝，不是做完，也不是崩了。
     */
    static final int EXIT_REFUSED = 1;

    /**
     * 「这一条库会从索引里静默消失」的码名。
     *
     * <p>与 {@link #USAGE_CODE} 同类：它不是拒绝码（拒绝码回答「哪个产物因为哪条条款被拒」），
     * 它回答「这次生成为什么没有产出」，所以同样不登记进 {@code Refusals}。
     */
    static final String LIBRARY_PATH_UNRESOLVED = "HOST_INDEX_LIBRARY_PATH_UNRESOLVED";

    /**
     * 版本清单里有一条库既没有下载路径、也解析不出 maven 坐标。
     *
     * <p>这是「算不出来」而不是「缺件」：缺件有坐标可写进 missing 一档，算不出来连它是谁都点不出来。
     * 不产出索引是因为 coverage 会把它算成「本来就没有」——那正是「跳过的东西变成产品输入」。
     */
    static final class LibraryPathUnresolved extends RuntimeException {
        private static final long serialVersionUID = 1L;

        LibraryPathUnresolved(String coordinate, String relative, String why) {
            super(coordinate + "（" + relative + "）" + why
                    + "：索引会少这一片类，而下游会把它们读成「这一版本来就没有」。"
                    + "补齐库，或用 " + MISSING_LIBRARIES_FLAG + " tolerate 显式声明按缺的跑");
        }
    }

    /** 库根下解析到的一个版本（{@code group:artifact} 下的一个 {@code artifact-<version>.jar}）。 */
    record VersionedJar(String version, Path jar) {}

    /**
     * 磁盘上这个 {@code group:artifact} 已经解析到的版本（只认 {@code artifact-<version>.jar}，分类器变体不算）。
     *
     * <p>为什么要这一步：库里留下哪一版由拉库脚本决定（同一 group:artifact 只留最高版本），而版本 json
     * 点的是清单上那一版。只按坐标要路径，会把「按规则故意不取的那一条」判成缺件；按 group:artifact
     * 归位再判，两边就是同一条规则。
     */
    static java.util.List<VersionedJar> resolvedVersions(java.util.List<Path> roots, String coordinate)
            throws IOException {
        String[] parts = coordinate.split(":");
        java.util.List<VersionedJar> found = new java.util.ArrayList<>();
        if (parts.length < 2 || parts[0].isBlank() || parts[1].isBlank()) {
            return found;
        }
        Path baseTail = Path.of(parts[0].replace('.', '/')).resolve(parts[1]);
        for (Path root : roots) {
            Path base = root.resolve(baseTail);
            if (!java.nio.file.Files.isDirectory(base)) {
                continue;
            }
            try (java.util.stream.Stream<Path> versionDirectories = java.nio.file.Files.list(base)) {
                for (Path versionDirectory : versionDirectories.sorted().toList()) {
                    String version = versionDirectory.getFileName().toString();
                    Path jar = versionDirectory.resolve(parts[1] + "-" + version + ".jar");
                    if (java.nio.file.Files.isRegularFile(jar)) {
                        found.add(new VersionedJar(version, jar));
                    }
                }
            }
        }
        return found;
    }

    /** 已解析到的最高版本；同版本多份时按路径定序，结果与线程调度无关。 */
    static java.util.Optional<VersionedJar> highestVersion(java.util.List<VersionedJar> candidates) {
        return candidates.stream()
                .max(java.util.Comparator.comparing(VersionedJar::version, HostIndexJarMain::compareVersions)
                        .thenComparing(entry -> entry.jar().toString()));
    }

    /** 点分数字版本按段比；任一侧不是点分数字时退化成字符串比（确定性优先，不猜「2.10-rc1」的大小）。 */
    static int compareVersions(String left, String right) {
        java.util.List<Integer> leftSegments = numericSegments(left);
        java.util.List<Integer> rightSegments = numericSegments(right);
        if (leftSegments.isEmpty() || rightSegments.isEmpty()) {
            return left.compareTo(right);
        }
        int width = Math.max(leftSegments.size(), rightSegments.size());
        for (int index = 0; index < width; index++) {
            int leftSegment = index < leftSegments.size() ? leftSegments.get(index) : 0;
            int rightSegment = index < rightSegments.size() ? rightSegments.get(index) : 0;
            if (leftSegment != rightSegment) {
                return Integer.compare(leftSegment, rightSegment);
            }
        }
        return 0;
    }

    private static java.util.List<Integer> numericSegments(String version) {
        java.util.List<Integer> segments = new java.util.ArrayList<>();
        for (String segment : version.trim().split("\\.", -1)) {
            if (segment.isEmpty() || !segment.chars().allMatch(Character::isDigit)) {
                return java.util.List.of();
            }
            segments.add(Integer.parseInt(segment));
        }
        return segments;
    }

    /**
     * 把版本清单的展开结果写成台账（{@code coordinate<TAB>status<TAB>reason<TAB>path}），读回仍走
     * {@link #readLibraryManifest}——一个格式、一份解析实现，免得「按 json 展开」与「按台账读」两处漂。
     *
     * <p>「后声明的赢」在这里就是同一坐标后写覆盖前写：与 classpath 语义一致。
     */
    static Path writeVersionJsonInventory(java.util.Map<String, String[]> inventory) throws IOException {
        Path manifest = java.nio.file.Files.createTempFile("unimute-library-manifest-", ".tsv");
        StringBuilder text = new StringBuilder("coordinate\tstatus\treason\tpath\n");
        for (java.util.Map.Entry<String, String[]> entry : inventory.entrySet()) {
            String[] row = entry.getValue();
            text.append(entry.getKey()).append('\t').append(row[0]).append('\t').append(row[1])
                    .append('\t').append(row[2]).append('\n');
        }
        java.nio.file.Files.write(manifest, text.toString().getBytes(StandardCharsets.UTF_8));
        return manifest;
    }

    /**
     * 跑一次生成，返回退出码。分成「返回码」与「{@code main} 里 exit」两段是为了可测：参数错的四种形态
     * （参数不足、选项不成对、选项不认识、输入文件不在）必须能用一条用例断言「码 2 + stdout 一行 {@code 码: 证据}」，
     * 而不是靠去 spawn 一个进程读它的退出码。
     */
    static int run(String[] args, PrintStream out, PrintStream err) throws IOException {
        if (args.length < 4) {
            return usage(out, err, "参数不足：需要 <client.jar> <" + MOJMAP + "|" + INTERMEDIARY
                    + "> <mapping-file> <out.jar|目录>，收到 " + args.length + " 个参数");
        }
        java.util.List<Path> extras = new java.util.ArrayList<>();
        Path alias = null;
        Path srgTable = null;
        Path mojmapTable = null;
        Path aliasTable = null;
        Path yarnAlias = null;
        Path srgToIntermediaryTable = null;
        Path shimJar = null;
        Path libraryList = null;
        Path libraryManifest = null;
        Path libraryVersionJson = null;
        String missingLibraries = "refuse";
        java.util.List<Path> libraryRoots = new java.util.ArrayList<>();
        for (int index = 4; index < args.length; index += 2) {
            if (index + 1 >= args.length) {
                return usage(out, err, "选项没有取值: " + args[index]);
            }
            switch (args[index]) {
                case ALIAS_FLAG -> alias = Path.of(args[index + 1]);
                case EXTRA_FLAG -> extras.add(Path.of(args[index + 1]));
                case LIBRARY_LIST_FLAG -> libraryList = Path.of(args[index + 1]);
                case LIBRARY_VERSION_JSON_FLAG -> libraryVersionJson = Path.of(args[index + 1]);
                case LIBRARY_ROOT_FLAG -> libraryRoots.add(Path.of(args[index + 1]));
                case MISSING_LIBRARIES_FLAG -> missingLibraries = args[index + 1];
                case LIBRARY_MANIFEST_FLAG -> libraryManifest = Path.of(args[index + 1]);
                case SRG_FLAG -> srgTable = Path.of(args[index + 1]);
                case MOJMAP_FLAG -> mojmapTable = Path.of(args[index + 1]);
                case ALIAS_FLAG_TSV -> aliasTable = Path.of(args[index + 1]);
                case YARN_FLAG -> yarnAlias = Path.of(args[index + 1]);
                case SRG_INTERMEDIARY_FLAG -> srgToIntermediaryTable = Path.of(args[index + 1]);
                case SHIM_FLAG -> shimJar = Path.of(args[index + 1]);
                default -> {
                    return usage(out, err, "不认识的选项: " + args[index]);
                }
            }
        }
        if (!MOJMAP.equals(args[1]) && !INTERMEDIARY.equals(args[1])) {
            return usage(out, err, "命名空间只能是 " + MOJMAP + " 或 " + INTERMEDIARY + "，收到: " + args[1]);
        }
        if ((srgTable == null) != (mojmapTable == null)) {
            return usage(out, err, "--srg 与 --mojmap 必须同时给：只有一边就答不出 SRG 成员的官方名");
        }
        if (!missingLibraries.equals("refuse") && !missingLibraries.equals("tolerate")) {
            return usage(out, err, MISSING_LIBRARIES_FLAG + " 只接受 refuse 或 tolerate，收到: " + missingLibraries);
        }
        boolean allowMissingLibraries = missingLibraries.equals("tolerate");
        Path clientJar = Path.of(args[0]);
        Path mappingFile = Path.of(args[2]);
        String unusable = firstMissingInput(
                clientJar, mappingFile, extras, srgTable, mojmapTable, aliasTable, yarnAlias,
                srgToIntermediaryTable, shimJar);
        if (unusable == null && libraryList != null && !java.nio.file.Files.isRegularFile(libraryList)) {
            unusable = "库清单不在: " + libraryList;
        }
        if (unusable == null && libraryManifest != null && !java.nio.file.Files.isRegularFile(libraryManifest)) {
            unusable = "库清单台账不在: " + libraryManifest;
        }
        if (unusable != null) {
            return usage(out, err, unusable);
        }
        HostNameMappings naming = switch (args[1]) {
            case MOJMAP -> HostNameMappings.fromProguardText(MOJMAP, mappingFile);
            default -> HostNameMappings.fromTinyV2(INTERMEDIARY, mappingFile);
        };
        HostSrgMappings officialNames =
                srgTable == null ? null : HostSrgMappings.withOfficialNames(srgTable, mojmapTable);
        HostNameMappings mojmapToIntermediary = aliasTable == null
                ? null
                : HostNameMappings.fromTinyV2("intermediary", aliasTable);
        HostNameMappings srgToIntermediary = srgToIntermediaryTable == null
                ? null
                : HostNameMappings.fromTinyV2("intermediary", srgToIntermediaryTable);
        Path output = Path.of(args[3]);
        // 启动自证：把这次产出绑到它的输入上。少了这一行，两份用不同客户端 jar / 不同映射表跑出来的日志
        // 长得一模一样，「我验的是哪一份」就说不清——索引这种产物只有内容，没有版本。
        out.println("host-index: source.jar=" + clientJar.getFileName()
                + " source.jar.sha256=" + HostIndexJarBuilder.sha256(clientJar)
                + " mapping=" + args[1]
                + " mapping.file=" + mappingFile.getFileName()
                + " mapping.sha256=" + HostIndexJarBuilder.sha256(mappingFile)
                + " extras=" + extras.size()
                + " alias.table=" + (aliasTable == null ? "none" : "present")
                + " srg.table=" + (srgTable == null ? "none" : "present")
                + " yarn.alias=" + (yarnAlias == null ? "none" : "present")
                + " shim.jar=" + (shimJar == null ? "none" : "present")
                // 指纹盖了几个类：只印指纹时读的人判不出它盖的是「整个生成器」还是「构建器自己那一个 class」，
                // 而后者正是过期索引冒充基准的口子。
                + " generator.classes=" + HostIndexJarBuilder.generatorComponents().size());
        // 库清单：库与客户端 jar 同一命名空间，**必须走同一条投影路径**（合成一个源再投影），
        // 而不是给库另写一份 remap——两份判据早晚漂，而症状是库里的 class_ 目标永远命中不了。
        Path librarySource = clientJar;
        // 并库时合成出来的临时 jar（没并库就是 null）。它必须与 clientJar 分开记：`--library-manifest`
        // 可以不带 `--library-list` 单独给，那时 librarySource 仍是真 client jar，
        // 按「只要走过库这一段就删」去删，删掉的就是用户的客户端 jar。
        Path mergedSource = null;
        int librariesDeclared = 0;
        if (libraryVersionJson != null) {
            // 版本 json 展开：**规则的唯一实现**在 LibraryApplicability（与 LoaderMain 共用），
            // 这样「生成索引时算几条」与「运行期算几条」永远是同一个数。
            java.util.List<Path> listed = new java.util.ArrayList<>();
            // 同一 group:artifact 在版本清单里出现多次是常态（Forge profile 会同时列 gson 2.10 与 2.10.1）：
            // 启动器的语义是**后声明的赢**（classpath 顺序），这里照做但逐条打印，绝不静默。
            java.util.List<String> listedCoordinates = new java.util.ArrayList<>();
            // 台账：每一条都记下它去哪了。没这一栏，「我们排除了 49 条 / 缺了 3 条」就又一次从报表上消失，
            // 而 declared 与 resolved 会双双等于「并进去的条数」——拿自己的数给自己作证。
            java.util.Map<String, String[]> inventory = new java.util.LinkedHashMap<>();
            int libraryIndex = 0;
            com.fasterxml.jackson.databind.JsonNode root;
            try (java.io.InputStream input = java.nio.file.Files.newInputStream(libraryVersionJson)) {
                root = new com.fasterxml.jackson.databind.ObjectMapper().readTree(input);
            }
            for (com.fasterxml.jackson.databind.JsonNode library : root.path("libraries")) {
                libraryIndex++;
                String declared = library.path("name").asText("");
                String relative = library.path("downloads").path("artifact").path("path").asText("");
                if (relative.isBlank()) {
                    relative = mavenPathOf(declared);
                }
                String coordinate = coordinateOf(declared, relative);
                if (coordinate.isBlank()) {
                    // 坐标读不出来也要有一条自己的记录行：匿名坐标折成同一条会让两条坏条目变成一条。
                    coordinate = "unnamed-library-" + libraryIndex;
                }
                // 同一个判据两处共用：平台适用 **且** 是主 artifact（分类器变体的 natives 不算）。
                // 生成器这侧也曾按「平台适用」就算一条，于是 natives 进了分母，coverage 永远 INCOMPLETE。
                if (!LibraryApplicability.isMergeableArtifact(library)) {
                    inventory.put(coordinate, new String[] {"excluded-by-rule", "natives-or-classifier-variant", ""});
                    continue;
                }
                if (!relative.endsWith(".jar")) {
                    // 版本 json 里也有非 jar 载荷（Forge 安装器的 `@lzma` 内嵌包这类）：它们不是类库，
                    // 记进台账（不进分母），不把它们算成「声明了却没解析到」。
                    out.println("library-list skipped non-jar relative=" + relative);
                    inventory.put(coordinate, new String[] {"excluded-by-rule", "non-jar", relative});
                    continue;
                }
                boolean found = false;
                for (Path root0 : libraryRoots) {
                    Path candidate = root0.resolve(relative);
                    if (java.nio.file.Files.isRegularFile(candidate)) {
                        int previous = listedCoordinates.indexOf(coordinate);
                        if (previous >= 0) {
                            out.println("library-list deduplicated coordinate=" + coordinate
                                    + " replaced=" + listed.get(previous).getFileName()
                                    + " by=" + candidate.getFileName());
                            listed.set(previous, candidate);
                        } else {
                            listed.add(candidate);
                            listedCoordinates.add(coordinate);
                        }
                        inventory.put(coordinate, new String[] {"included", "", candidate.toString()});
                        found = true;
                        break;
                    }
                }
                if (!found) {
                    // 坐标点的版本在库根下没有，但同一个 group:artifact 的**别的版本**在：
                    // CI 拉库的脚本按设计「同一 group:artifact 多版本只留最高版本」
                    // （`scripts/fetch-loader-libs.sh`，`library-skip reason=duplicate-version`），
                    // 而版本 json 里点的是低版本（1.20.1 清单点 gson:2.10，实际留的是 2.10.1）。
                    // 照坐标逐条要路径就把「按规则故意不取的那一条」判成缺件——同一份判断写成了两处。
                    // 这里按同一条规则先归位（取已解析到的最高版本），归位不到才判缺件。
                    java.util.Optional<VersionedJar> substituted =
                            highestVersion(resolvedVersions(libraryRoots, coordinate));
                    if (substituted.isPresent()) {
                        Path candidate = substituted.get().jar();
                        out.println("library-list substituted coordinate=" + coordinate
                                + " declared=" + relative + " resolved=" + candidate.getFileName()
                                + " reason=highest-resolved-version");
                        listed.add(candidate);
                        listedCoordinates.add(coordinate);
                        inventory.put(coordinate, new String[] {"included", "substituted-highest-version", candidate.toString()});
                        found = true;
                    }
                }
                if (!found) {
                    if (libraryManifest == null && !allowMissingLibraries) {
                        // 缺一件库 = 索引少一整片类，而下游会把这些类读成「这一版本来就没有」，转而去怪模组。
                        // 所以**由这一侧产出台账时**默认拒绝产出：要么补齐库，要么显式声明「这一轮就按缺的跑」。
                        //
                        // 调用方给了 --library-manifest（CI 走这条）时不由这一侧判：那份台账是它跑出来的，
                        // natives 之类的平台变体在它那边已经被按规则排除并记成 excluded-by-rule，条数与理由
                        // 都以它为准。这一侧再判一次，就是「一份判断两处实现」——实测会把 netty 的
                        // linux-aarch_64 变体判成缺件，让整次索引生成拒绝。
                        throw new LibraryPathUnresolved(coordinate, relative,
                                "在 " + libraryRoots.size() + " 个 --library-root 下都找不到");
                    }
                    // 显式要求宽松档时缺件仍是事实，不是噪声：进 missing 一档，declared 才会大于 resolved。
                    out.println("library-list missing relative=" + relative);
                    inventory.put(coordinate, new String[] {"missing", "not-found-under-library-root", relative});
                }
            }
            libraryList = java.nio.file.Files.createTempFile("unimute-library-list-", ".txt");
            java.nio.file.Files.write(libraryList,
                    String.join(System.lineSeparator(), listed.stream().map(Path::toString).toList())
                            .getBytes(StandardCharsets.UTF_8));
            // 台账由**展开这一步**写，读回仍走 readLibraryManifest——一个格式、一份解析实现，
            // 免得「按 json 展开」与「按台账读」两处对同一条库给出两种结论。
            // 调用方自己给了台账（CI 走这条）就用它的：那份台账是它跑出来并核过的，不该被这一轮覆盖。
            if (libraryManifest == null) {
                libraryManifest = writeVersionJsonInventory(inventory);
            }
        }
        if (libraryList != null) {
            java.util.List<String> lines = java.nio.file.Files.readAllLines(libraryList, StandardCharsets.UTF_8);
            java.util.List<Path> libraries = new java.util.ArrayList<>();
            for (String line : lines) {
                String trimmed = line.trim();
                if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                    continue;
                }
                Path library = Path.of(trimmed);
                if (!java.nio.file.Files.isRegularFile(library)) {
                    return usage(out, err, "库清单里的库不存在: " + trimmed);
                }
                libraries.add(library);
            }
            librariesDeclared = libraries.size();
            // 规模与耗时进日志：并几百个库 jar 是这条路径的常态，慢了要能一眼看出来。
            // 不做任何截断——截断会让 resolved 悄悄变小，而「少并了几个库」正是 coverage 判据要抓的东西。
            long startedAt = System.nanoTime();
            librarySource = HostIndexJarBuilder.mergeLibrarySources(clientJar, libraries);
            // 合成源是我们造的临时物，只在这一路生成结束时删；它是**随机文件名**，名字与字节都不许进产物
            // （见 HostIndexJarBuilder.IndexSource）。单独记一个引用，是为了删的时候只删自己造的那份。
            mergedSource = librarySource;
            long elapsedMillis = (System.nanoTime() - startedAt) / 1_000_000L;
            out.println("libraries.merge=" + librariesDeclared + " jars, " + elapsedMillis + " ms");
        }
        // 映射身份三键随产物走：类名与成员名是从哪一份字节改名来的（source.jar.sha256）、
        // 用哪一份表改的（下面三行）。少了这三行，消费方拿着产物判不出「表里本来就缺这一行」与
        // 「我们生成时写漏了」——而这两种解释指向完全不同的修法。
        java.util.Map<String, String> mappingIdentity = java.util.Map.of(
                HostIndexJarBuilder.MAPPING_NAMESPACE, args[1],
                HostIndexJarBuilder.MAPPING_TABLE, mappingFile.getFileName().toString(),
                HostIndexJarBuilder.MAPPING_TABLE_SHA256, HostIndexJarBuilder.sha256(mappingFile));
        // 库清单两数与覆盖结论要在**投影之前**算出来：按内容寻址命名时，这些键必须跟着字节一起参与算 sha，
        // 否则「写完之后再改 provenance」就是老缺口（字节变了、名字没变）。
        boolean libraryInventoryPresent = libraryList != null || libraryManifest != null;
        // 写成「声明几条 / 并进几条」：两数相等且大于 0 才是消费方敢说「本版本确实没有这个类」的凭据。
        //
        // **有台账时两个数都取自台账**：`declared = included + missing`、`resolved = included`。
        // 此前这里写的是 `librariesDeclared, librariesDeclared`——那是拿自己的数给自己作证（同义反复），
        // 于是 consumption 侧的 `coverage=COMPLETE` 永远成立，而「我们排除了 49 条」消失在报表里。
        LibraryManifestCounts counts = libraryManifest == null ? null : readLibraryManifest(libraryManifest);
        int inventoryDeclared = counts == null ? librariesDeclared : counts.declared();
        int inventoryResolved = counts == null ? librariesDeclared : counts.resolved();
        java.util.Map<String, String> inventory = libraryInventoryPresent
                ? HostIndexProvenance.libraryInventoryEntries(inventoryDeclared, inventoryResolved)
                : java.util.Map.of();
        java.util.Map<String, String> provenanceExtras = new java.util.LinkedHashMap<>(mappingIdentity);
        provenanceExtras.putAll(inventory);
        // 并库时投影器的输入是合成源（`host-index-sources-<随机>.jar`），它的名字与 sha 都只属于内部；
        // 出处必须是**真 client jar**：名字拿它当 stem、provenance 的 source.jar* 由构建器强制覆盖成它。
        HostIndexJarBuilder.IndexSource source = new HostIndexJarBuilder.IndexSource(librarySource, clientJar);
        HostIndexJarBuilder.Projection projection;
        if (java.nio.file.Files.isDirectory(output)) {
            projection = HostIndexJarBuilder.projectAddressed(
                    source, output, naming, extras, officialNames, mojmapToIntermediary,
                    srgToIntermediary, yarnAlias, shimJar, provenanceExtras);
        } else {
            projection = HostIndexJarBuilder.project(
                    librarySource, output, naming, extras, officialNames, mojmapToIntermediary,
                    srgToIntermediary, yarnAlias, shimJar);
            // 显式给了文件名时，名字由调用方决定、与内容寻址无关，所以这几步写在这里不会让名字失真；
            // 键值仍取自同一个产出方（sourceIdentityEntries / libraryInventoryEntries），不与按内容寻址那条路分叉。
            HostIndexProvenance.writeProvenanceEntries(projection.jar(), mappingIdentity);
            if (libraryInventoryPresent) {
                HostIndexProvenance.writeLibraryInventory(projection.jar(), inventoryDeclared, inventoryResolved);
            }
            HostIndexProvenance.rewriteSourceIdentity(projection.jar(), clientJar);
            // 字节刚被改过，报出去的 sha 必须按**现在盘上这份**重算，不许沿用改名之前的那个数。
            projection = new HostIndexJarBuilder.Projection(
                    projection.jar(),
                    HostIndexJarBuilder.sha256(projection.jar()),
                    projection.namespace(),
                    projection.sourceClasses(),
                    projection.mappedClasses(),
                    projection.members(),
                    projection.extraClasses());
        }
        if (libraryInventoryPresent) {
            out.println("libraries.declared=" + inventoryDeclared + " libraries.resolved=" + inventoryResolved);
            if (counts != null) {
                // 三档必须同行可见：excluded-by-rule **不进分母**，但它「排除了几条、为什么」必须能被读到——
                // 只给总数等于「我们排除了 49 条」又一次从报表上消失。
                out.println("libraries.manifest=present included=" + counts.included() + " missing=" + counts.missing()
                        + " excluded-by-rule=" + counts.excludedByRule() + " reasons=" + counts.reasonBreakdown());
                out.println("host-index coverage=" + (counts.complete() ? "HOST_COMPLETE" : "HOST_INCOMPLETE")
                        + " declared=" + counts.declared() + " resolved=" + counts.resolved()
                        + " missing=" + counts.missing() + (counts.missing() == 0 ? "" : " " + counts.missingCoordinates()));
            } else {
                out.println("libraries.manifest=absent reason=没有台账：declared/resolved 取并入的条数，"
                        + "coverage 这一格不许据此升级成 COMPLETE");
            }
        }
        if (mergedSource != null) {
            java.nio.file.Files.deleteIfExists(mergedSource);
        }
        out.println("namespace=" + projection.namespace());
        out.println("source.classes=" + projection.sourceClasses());
        out.println("mapping.table.classes=" + naming.classCount());
        out.println("mapping.table.methods=" + naming.methodCount());
        out.println("mapped.classes=" + projection.mappedClasses());
        out.println("index.classes=" + (projection.sourceClasses() + projection.extraClasses()));
        out.println("index.classes.from.overlay=" + projection.extraClasses());
        out.println("type.alias.table=" + (mojmapToIntermediary == null ? "none" : "present"));
        out.println("type.alias.yarn=" + (yarnAlias == null ? "none" : "present"));
        out.println("mapped.members=" + projection.members().mapped());
        out.println("total.members=" + projection.members().total());
        out.println("mapped.member.ratio=" + String.format(java.util.Locale.ROOT, "%.4f", projection.members().ratio()));
        out.println("classes.with.zero.mapped.members=" + projection.members().zeroMappedClasses().size());
        out.println("jar=" + projection.jar());
        out.println("sha256=" + projection.sha256());
        if (alias != null) {
            writeAlias(projection, alias, out);
        }
        // 判决行：进程退出前必须有一行能归因的结论。参数错那一路印的是 HOST_INDEX_USAGE，这一路是做完。
        // 少了它，`exit 0/1/2` 在日志里都读不出「是参数错、是被拒、还是崩了」。
        out.println("host-index: verdict=OK");
        return EXIT_PLANNED;
    }

    /**
     * 把产物字节复制到固定名，并当场回读核对：字节要一致、sha 要一致、provenance 要是 {@code PRESENT}。
     *
     * <p>任何一条不成立就抛——固定名只有「消费方按名字读」这一个用途，写成一份和按内容寻址那份不一样的字节，
     * 等于同时给了两个人两份「同一份索引」的承诺。
     */
    private static void writeAlias(
            HostIndexJarBuilder.Projection projection, Path alias, PrintStream out) throws IOException {
        Path source = projection.jar();
        if (source.toAbsolutePath().normalize().equals(alias.toAbsolutePath().normalize())) {
            throw new IllegalArgumentException("固定名与按内容寻址的产物是同一个路径，alias 没有意义: " + alias);
        }
        Path parent = alias.toAbsolutePath().getParent();
        if (parent == null || !java.nio.file.Files.isDirectory(parent)) {
            throw new IllegalArgumentException("alias 所在目录不存在: " + alias);
        }
        java.nio.file.Files.copy(source, alias, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        String written = HostIndexJarBuilder.sha256(alias);
        if (!written.equals(projection.sha256())) {
            throw new IllegalStateException(
                    "固定名的字节与按内容寻址的产物不一致（" + written + " vs " + projection.sha256() + "）: " + alias);
        }
        HostIndexJarBuilder.ProvenanceState state = HostIndexProvenance.provenanceState(alias);
        if (state != HostIndexJarBuilder.ProvenanceState.PRESENT) {
            throw new IllegalStateException("固定名的 provenance 不是 PRESENT（是 " + state.label() + "）: " + alias);
        }
        out.println("alias=" + alias);
        out.println("alias.sha256=" + written);
        out.println("alias.provenance=" + state.label());
    }

    /**
     * 命令行不成立：**stdout 一行 {@code 码: 证据}**、用法进 stderr、返回 {@link #EXIT_USAGE}。
     *
     * <p>码走 stdout 而不是 stderr，与产品路的判决行同一侧：读日志的人先看到相同的位置，再决定要不要读用法。
     * 用法本身留在 stderr——它是给人改命令用的，不是判决的一部分。
     */
    /**
     * 库清单台账的三档计数。
     *
     * <p>三档的语义由台账自己给（`fetch-loader-libs.sh` 产出），这里只负责把它们分开：
     * <ul>
     *   <li>{@code included}：并进了索引；</li>
     *   <li>{@code excluded-by-rule}：按平台/分类器规则排除的（不是「拿不到」，也不是「没声明」）；</li>
     *   <li>{@code missing}：台账说要有、这一版拿不到。</li>
     * </ul>
     *
     * <p>{@code declared = included + missing}、{@code resolved = included}：**排除的不进分母**，
     * 所以「我们按规则排除了几条」不会稀释分母、也不会被算成缺口；但它必须可见（理由分布同行走出去）。
     */
    record LibraryManifestCounts(
            int included, int missing, int excludedByRule, String reasonBreakdown, java.util.List<String> missingList) {

        int declared() {
            return included + missing;
        }

        int resolved() {
            return included;
        }

        boolean complete() {
            return missing == 0;
        }

        String missingCoordinates() {
            return "missing-coordinates=" + String.join(",", missingList);
        }
    }

    /**
     * 读台账：每行 {@code coordinate<TAB>status<TAB>reason<TAB>path}；首行表头与空行、{@code #} 注释跳过。
     *
     * <p>三种状态以外的值**不许被静默忽略**：那是台账格式变了而我们没跟上，折进任何一档都会让
     * {@code coverage} 说一句不成立的话。
     */
    static LibraryManifestCounts readLibraryManifest(java.nio.file.Path manifest) throws java.io.IOException {
        int included = 0;
        int missing = 0;
        int excluded = 0;
        java.util.List<String> missingCoordinates = new java.util.ArrayList<>();
        java.util.Map<String, Integer> reasons = new java.util.TreeMap<>();
        for (String line : java.nio.file.Files.readAllLines(manifest, java.nio.charset.StandardCharsets.UTF_8)) {
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                continue;
            }
            String[] parts = trimmed.split("	", -1);
            if (parts.length < 2 || "coordinate".equals(parts[0])) {
                continue;
            }
            String coordinate = parts[0];
            String status = parts[1];
            String reason = parts.length > 2 ? parts[2] : "";
            switch (status) {
                case "included" -> included++;
                case "missing" -> {
                    missing++;
                    missingCoordinates.add(coordinate);
                }
                case "excluded-by-rule" -> {
                    excluded++;
                    reasons.merge(reason.isBlank() ? "unspecified" : reason, 1, Integer::sum);
                }
                default -> throw new IllegalArgumentException(
                        "台账里出现不认识的状态 \"" + status + "\"（坐标 " + coordinate + "）：三档之外的值不许折进任何一档");
            }
        }
        StringBuilder breakdown = new StringBuilder();
        reasons.entrySet().stream()
                .sorted(java.util.Map.Entry.<String, Integer>comparingByValue().reversed()
                        .thenComparing(java.util.Map.Entry.comparingByKey()))
                .forEach(entry -> {
                    if (breakdown.length() > 0) {
                        breakdown.append(' ');
                    }
                    breakdown.append(entry.getKey()).append('=').append(entry.getValue());
                });
        if (excluded == 0) {
            breakdown.append("none");
        }
        return new LibraryManifestCounts(
                included, missing, excluded, breakdown.toString(), java.util.List.copyOf(missingCoordinates));
    }

    private static int usage(PrintStream out, PrintStream err, String problem) {
        out.println(USAGE_CODE + ": " + problem);
        err.println("用法: HostIndexJarMain <client.jar> <"
                + MOJMAP + "|" + INTERMEDIARY
                + "> <mapping-file> <out.jar|目录> [--alias <固定名文件>] [--extra <运行时补进来的 jar>]…"
                + " [--srg <tsrg2> --mojmap <client.txt>] [--shim <加载器的 loader-dist jar>]"
                + " [--library-version-json <版本 json> --library-root <库根>…]"
                + " [" + MISSING_LIBRARIES_FLAG + " refuse|tolerate]");
        err.println("  --extra 的类按 mojmap 原名写入；给 --srg/--mojmap 时它们的成员名一并从 SRG 换成 mojmap");
        return EXIT_USAGE;
    }

    /**
     * 第一个不在场的输入文件，没有就返回 {@code null}。
     *
     * <p>为什么要在这里判一次而不是让生成器抛：生成器抛的 {@code IllegalArgumentException} 会以退出码 1 结束，
     * 与 {@code EXIT_REFUSED} 同数、又没有判决行。输入文件不在是**调用方的命令行错了**，必须与「我们拒绝了某个产物」
     * 分开成两个数。判据与生成器的 {@code requireFile} 一致（普通文件），免得两层对同一个路径给出两种结论。
     */
    private static String firstMissingInput(
            Path clientJar,
            Path mappingFile,
            java.util.List<Path> extras,
            Path srgTable,
            Path mojmapTable,
            Path aliasTable,
            Path yarnAlias,
            Path srgToIntermediary,
            Path shimJar) {
        java.util.LinkedHashMap<String, Path> inputs = new java.util.LinkedHashMap<>();
        recordInput(inputs, "clientJar", clientJar);
        recordInput(inputs, "mappingFile", mappingFile);
        for (int index = 0; index < extras.size(); index++) {
            recordInput(inputs, "--extra[" + index + "]", extras.get(index));
        }
        recordInput(inputs, "--srg", srgTable);
        recordInput(inputs, "--mojmap", mojmapTable);
        recordInput(inputs, "--alias-table", aliasTable);
        recordInput(inputs, "--yarn-alias", yarnAlias);
        recordInput(inputs, "--srg-intermediary", srgToIntermediary);
        recordInput(inputs, "--shim", shimJar);
        for (java.util.Map.Entry<String, Path> entry : inputs.entrySet()) {
            Path absolute = entry.getValue().toAbsolutePath().normalize();
            if (!java.nio.file.Files.isRegularFile(absolute)) {
                return entry.getKey() + " 不是普通文件（不存在或不是文件）: " + absolute;
            }
        }
        return null;
    }

    /** 没给这个选项就不进表：这是「选项缺席」，不是「守卫住一个 null 然后静默返回」。 */
    private static void recordInput(java.util.Map<String, Path> inputs, String what, Path path) {
        java.util.Optional.ofNullable(path).ifPresent(present -> inputs.put(what, present));
    }

    /** {@code group:artifact:version[:classifier]} → maven 布局的相对路径；形态不合就返回空串。 */
    private static String mavenPathOf(String coordinates) {
        String[] parts = coordinates.split(":");
        if (parts.length < 3) {
            return "";
        }
        String group = parts[0].replace('.', '/');
        String artifact = parts[1];
        String version = parts[2];
        String classifier = parts.length > 3 ? "-" + parts[3] : "";
        return group + "/" + artifact + "/" + version + "/" + artifact + "-" + version + classifier + ".jar";
    }

    /** 版本清单里的 {@code group:artifact}（用于「同坐标后来的赢」，与 classpath 语义一致）。 */
    private static String coordinateOf(String name, String relative) {
        String[] parts = name.split(":");
        if (parts.length >= 2) {
            return parts[0] + ":" + parts[1];
        }
        return relative;
    }
}
