package dev.unimute.host.patch;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 「本次加载集合里，有谁真的需要某条上游补丁」——按模组字节码里的**引用**回答，不按模组 id 回答。
 *
 * <h2>为什么是字节码引用，而不是声明</h2>
 *
 * <p>需要一条补丁的模组，在字节码里一定留下了痕迹：要继承 {@code Ingredient} 的类，{@code super_class}
 * 就是它；要调 {@code MappedRegistry.getKnownRegistries()} 的类，常量池里就有那条 {@code Methodref}。
 * 而「声明」这一侧没有对称的信息——Forge 生态没有一条元数据写着「我用到 Ingredient 可继承」。
 * 按声明判会漏掉绝大多数，漏掉的后果是模组在链接期撞 {@code NoSuchMethodError}，错误指向它自己。
 *
 * <h2>证据形态</h2>
 *
 * <p>每一条需求都带 {@code because}（哪件制品）与 {@code evidence}（制品里哪个类、哪一处引用）。
 * 这两样进 {@code UPSTREAM_PATCH applied} 那一行——没有证据的「应用」等于替模组猜需求。
 *
 * <h2>嵌套 jar</h2>
 *
 * <p>Java-in-Jar 在 Forge/Fabric 生态都合法且常见（{@code META-INF/jars/**}、{@code META-INF/jarjar/**}）。
 * 只扫顶层条目会让「嵌在里面的那件模组需要补丁」这件事整个消失，而症状与「没人需要」一模一样。
 * 所以这里递归进去，证据里带上嵌套路径。
 *
 * <h2>冲突</h2>
 *
 * <p>两件制品对同一目标要求**相反**的终态时（一条要摘 {@code final}、另一条自己的 AT 写着
 * {@code +f} 要保住 {@code final}），没有能同时满足两边的字节。按项目口径这属于冲突类：
 * 带码拒绝并点名两侧，不挑一个继续跑。
 */
public final class UpstreamPatchDemand {

    /** 嵌套 jar 的位置前缀（两个生态各一套，读的是同一件事）。 */
    private static final List<String> NESTED_PREFIXES = List.of("META-INF/jars/", "META-INF/jarjar/");

    /** 递归深度上限：JiJ 里再套 JiJ 是合法的，但无限递归不是我们要支持的形态。 */
    private static final int MAX_DEPTH = 3;

    /** 一条需求：哪条补丁、被谁需要、证据是什么。 */
    public record Site(String patchId, String target, String member, String because, String evidence) {
        public Site {
            if (because == null || because.isBlank() || evidence == null || evidence.isBlank()) {
                throw new IllegalArgumentException(patchId + " 的需求没有证据："
                        + "「应用了但说不出为什么」和「没人需要」在日志里长得一样");
            }
        }

        /** 日志行：{@code UPSTREAM_PATCH applied id=… target=… member=… because=…(证据)}。 */
        public String line() {
            return "UPSTREAM_PATCH applied id=" + patchId + " target=" + target
                    + (member == null || member.isEmpty() ? "" : " member=" + member)
                    + " because=" + because + "(" + evidence + ")";
        }
    }

    /** 一条拒绝：冲突在装配期就判死，不进字节。 */
    public record Refusal(String code, String detail) {}

    /** 本次的需求计划。 */
    public record Plan(List<Site> sites, List<Refusal> refusals) {

        public Plan {
            sites = List.copyOf(sites);
            refusals = List.copyOf(refusals);
        }

        public static Plan empty() {
            return new Plan(List.of(), List.of());
        }

        public boolean demands(String patchId) {
            for (Site site : sites) {
                if (site.patchId().equals(patchId)) {
                    return true;
                }
            }
            return false;
        }

        public List<Site> sitesFor(String patchId) {
            List<Site> matching = new ArrayList<>();
            for (Site site : sites) {
                if (site.patchId().equals(patchId)) {
                    matching.add(site);
                }
            }
            return matching;
        }

        /** 这一份计划点名了哪些类：{@code ViewPatches} 的快路径按它判「要不要动字节」。 */
        public Set<String> targets() {
            Set<String> targets = new LinkedHashSet<>();
            for (Site site : sites) {
                targets.add(site.target());
            }
            return targets;
        }

        public String summary() {
            List<String> ids = new ArrayList<>();
            for (Site site : sites) {
                if (!ids.contains(site.patchId())) {
                    ids.add(site.patchId());
                }
            }
            return "upstream-patch plan entries=" + UpstreamPatchTable.entries().size()
                    + " demanded=" + ids.size() + " ids=" + (ids.isEmpty() ? "-" : String.join(",", ids));
        }
    }

    private UpstreamPatchDemand() {}

    /**
     * 扫这批制品，算出「谁需要哪条补丁」。
     *
     * @param modJars 本次计划里每件制品的 jar 路径（传不进来时调用方给空表，那就是「没人需要」）
     */
    public static Plan plan(List<Path> modJars) {
        Map<String, Site> sites = new LinkedHashMap<>();
        List<Refusal> refusals = new ArrayList<>();
        for (Path jar : modJars) {
            Scan scan = new Scan();
            scanJar(jar, jar.getFileName().toString(), scan, 0);
            sites.putAll(scan.sites);
            refusals.addAll(scan.conflicts());
        }
        return new Plan(new ArrayList<>(sites.values()), refusals);
    }

    /** 一次扫描的累积结果：同一处证据只留第一条（重复的需求不该让日志翻倍）。 */
    private static final class Scan {
        private final Map<String, Site> sites = new LinkedHashMap<>();
        /** 目标（mojmap 名）→ 哪件制品要求保住 final。 */
        private final Map<String, String> finalKept = new LinkedHashMap<>();

        private void demand(UpstreamPatchTable.Entry entry, String because, String evidence) {
            String key = entry.id() + "|" + because;
            sites.putIfAbsent(key, new Site(entry.id(), entry.targetHostClass(),
                    entry.member().isEmpty() ? "" : entry.member(), because, evidence));
        }

        private List<Refusal> conflicts() {
            List<Refusal> out = new ArrayList<>();
            for (UpstreamPatchTable.Entry entry : UpstreamPatchTable.entries()) {
                if (!"public-f".equals(entry.access())) {
                    continue;
                }
                for (Map.Entry<String, String> keep : finalKept.entrySet()) {
                    if (!keep.getKey().equals(entry.mojmapClass())) {
                        continue;
                    }
                    out.add(new Refusal(dev.unimute.failure.Refusals.ACCESS_TRANSFORMER_FINAL_CONFLICT,
                            entry.id() + " 要求摘掉 " + entry.mojmapClass() + " 的 final（上游 "
                                    + entry.upstreamEvidence() + "），而 " + keep.getValue()
                                    + " 自己的 accesstransformer.cfg 写着 +f（要保住 final）："
                                    + "同一目标两个相反的终态，没有能同时满足两边的字节。"
                                    + "去掉其中一条声明后重试"));
                }
            }
            return out;
        }
    }

    /** 读一件制品（可能是 jar，也可能是 jar 里嵌的 jar 的字节）。 */
    private static void scanJar(Path jar, String label, Scan scan, int depth) {
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            var entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                String name = entry.getName();
                if (name.endsWith(".class") && !name.startsWith("META-INF/versions/")) {
                    try (InputStream input = zip.getInputStream(entry)) {
                        scanClass(input.readAllBytes(), label + "!" + name, scan);
                    }
                } else if (name.equals("META-INF/accesstransformer.cfg")) {
                    try (InputStream input = zip.getInputStream(entry)) {
                        readFinalClaims(new String(input.readAllBytes(), StandardCharsets.UTF_8),
                                label + "!" + name, scan);
                    }
                } else if (depth < MAX_DEPTH && name.startsWith("META-INF/") && name.endsWith(".jar")) {
                    for (String prefix : NESTED_PREFIXES) {
                        if (!name.startsWith(prefix)) {
                            continue;
                        }
                        java.nio.file.Path temp = java.nio.file.Files.createTempFile("unimute-nested", ".jar");
                        try (InputStream input = zip.getInputStream(entry)) {
                            java.nio.file.Files.write(temp, input.readAllBytes());
                        }
                        try {
                            scanJar(temp, label + "!" + name, scan, depth + 1);
                        } finally {
                            java.nio.file.Files.deleteIfExists(temp);
                        }
                        break;
                    }
                }
            }
        } catch (IOException unreadable) {
            // 「这次没读到」不是「没人需要」：抛出去，让装配段带码拒绝，别静默降级成「零需求」。
            throw new IllegalStateException("UPSTREAM_PATCH_DEMAND_UNREADABLE: " + jar + "（" + unreadable + "）", unreadable);
        }
    }

    /** 模组自己的 AT 里「保住 final」的声明（`+f`）；它和上游的 `public-f` 是同一目标上的相反要求。 */
    private static void readFinalClaims(String content, String source, Scan scan) {
        for (String line : content.split("\n")) {
            int comment = line.indexOf('#');
            String text = (comment < 0 ? line : line.substring(0, comment)).trim();
            if (text.isEmpty()) {
                continue;
            }
            String[] cells = text.split("\\s+");
            if (cells.length < 2 || !cells[0].endsWith("+f")) {
                continue;
            }
            scan.finalKept.putIfAbsent(cells[1], source);
        }
    }

    /** 一份类字节：把「扩展点引用」与「成员引用」都记下来，再按补丁表的判据对照。 */
    private static void scanClass(byte[] bytes, String where, Scan scan) {
        ClassReader reader = new ClassReader(bytes);
        reader.accept(new ClassVisitor(Opcodes.ASM9) {
            private String self;

            @Override
            public void visit(int version, int access, String name, String signature, String superName,
                    String[] interfaces) {
                this.self = name;
                for (UpstreamPatchTable.Entry entry : UpstreamPatchTable.entries()) {
                    if (entry.kind() != UpstreamPatchTable.Kind.CLASS_ACCESS) {
                        continue;
                    }
                    boolean extendsTarget = entry.targetHostClass().equals(superName);
                    boolean implementsTarget = interfaces != null
                            && List.of(interfaces).contains(entry.targetHostClass());
                    if (extendsTarget || implementsTarget) {
                        scan.demand(entry, where, self + (extendsTarget ? " extends " : " implements ")
                                + entry.targetHostClass());
                    }
                }
            }

            @Override
            public MethodVisitor visitMethod(int access, String name, String descriptor, String signature,
                    String[] exceptions) {
                return new MethodVisitor(Opcodes.ASM9) {
                    @Override
                    public void visitMethodInsn(int opcode, String owner, String name, String descriptor,
                            boolean isInterface) {
                        memberRef(owner, name, descriptor);
                    }

                    @Override
                    public void visitFieldInsn(int opcode, String owner, String name, String descriptor) {
                        memberRef(owner, name, descriptor);
                    }

                    private void memberRef(String owner, String name, String descriptor) {
                        for (UpstreamPatchTable.Entry entry : UpstreamPatchTable.entries()) {
                            if (!entry.targetHostClass().equals(owner)) {
                                continue;
                            }
                            String wanted = entry.member().isEmpty() ? "" : entry.member().split("\\(")[0];
                            boolean hits = switch (entry.kind()) {
                                case MEMBER_ACCESS, STATIC_MEMBER -> !wanted.isEmpty() && wanted.equals(name);
                                case CLASS_ACCESS -> true;
                            };
                            if (!hits) {
                                continue;
                            }
                            // 声明了描述符的成员补丁必须连描述符一起对上：只按名字会把另一个重载当成需求。
                            if (!entry.descriptor().isEmpty() && !entry.descriptor().equals(descriptor)) {
                                continue;
                            }
                            scan.demand(entry, where, self + "." + name + descriptor);
                        }
                    }
                };
            }

            @Override
            public FieldVisitor visitField(int access, String name, String descriptor, String signature,
                    Object value) {
                return null;
            }
        }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
    }
}
