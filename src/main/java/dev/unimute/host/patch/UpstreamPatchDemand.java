package dev.unimute.host.patch;

import dev.unimute.host.HostJournal;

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

    /**
     * 本次的需求计划。
     *
     * <p>{@code referencedClasses} / {@code referencedMembers} 是**按需 AT 的判据**：上游比我们多的那几条
     * 放宽行按「有制品引用了这个类 / 这个 类#成员」决定要不要应用。它们与 {@code sites} 分开是因为粒度不同：
     * 一条 site 是我们实现的一条补丁，而一条放宽行只需要知道「有没有人引用到它」。
     */
    public record Plan(
            List<Site> sites,
            List<Refusal> refusals,
            Set<String> referencedClasses,
            Set<String> referencedMembers) {

        public Plan {
            sites = List.copyOf(sites);
            refusals = List.copyOf(refusals);
            referencedClasses = Set.copyOf(referencedClasses);
            referencedMembers = Set.copyOf(referencedMembers);
        }

        public static Plan empty() {
            return new Plan(List.of(), List.of(), Set.of(), Set.of());
        }

        /**
         * 「本次构建要最宽的面」——编译视图用它。
         *
         * <p>编译期没有「模组集合」这个概念：我们的垫片要能编过，就得看见上游补丁后的完整面。
         * 判据与运行期同一条（{@code demandsEntry}），只是需求源换成「全部」——**同一份规则、两份需求**，
         * 不是两份规则。运行期仍按模组引用判。
         */
        public static Plan all() {
            List<Site> sites = new ArrayList<>();
            for (UpstreamPatchTable.Entry entry : UpstreamPatchTable.entries()) {
                sites.add(new Site(entry.id(), entry.targetHostClass(), entry.member(), "<compile-view>",
                        "编译期需求=全量（垫片要编过就必须看见上游补丁后的完整面）"));
            }
            for (UpstreamPatchTable.Behavior behavior : UpstreamPatchTable.behaviors()) {
                sites.add(new Site(behavior.id(), behavior.targetHostClass(), "", "<compile-view>",
                        "编译期需求=全量（同上）"));
            }
            return new Plan(sites, List.of(), Set.of(), Set.of());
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

        /**
         * 这条补丁这次要不要应用。
         *
         * <p>两条判据取或：①扫描时落了 site（带制品与引用点的证据）；②引用集合里出现了它的目标
         * （类级补丁看类引用，成员级补丁看 {@code 类#成员}）。第二条是给「只有引用、没有落 site」的形态留的——
         * 例如装配期只拿到了引用集合，或者用例直接构造一份需求。
         */
        /** 这条补丁 id 本次要不要应用（成员组那类没有 {@code Entry}，按 id 问）。 */
        public boolean demandsEntry(String patchId) {
            return !sitesFor(patchId).isEmpty();
        }

        public boolean demandsEntry(UpstreamPatchTable.Entry entry) {
            if (!sitesFor(entry.id()).isEmpty()) {
                return true;
            }
            return switch (entry.kind()) {
                case CLASS_ACCESS -> referencedClasses.contains(entry.targetHostClass());
                case MEMBER_ACCESS, STATIC_MEMBER ->
                        referencedMembers.contains(entry.targetHostClass() + "#" + entry.member().split("\\(")[0]);
                // BEHAVIOR 的条目是成员组，不走 Entry 这条判据（见 Plan.all 与 demandsEntry(String)）。
                case BEHAVIOR -> false;
            };
        }

        /** 这一份计划点名了哪些类：{@code ViewPatches} 的快路径按它判「要不要动字节」。 */
        public Set<String> targets() {
            Set<String> targets = new LinkedHashSet<>();
            for (Site site : sites) {
                targets.add(site.target());
            }
            for (UpstreamPatchTable.Entry entry : UpstreamPatchTable.entries()) {
                if (demandsEntry(entry)) {
                    targets.add(entry.targetHostClass());
                }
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
     * 加载器**自己**的字节引用到了哪些类。
     *
     * <p>为什么这也算「需求」：我们的垫片会 {@code (IForgeBlockState) (Object) state} 这样收窄原版对象，
     * 接口注入没做就是 {@code ClassCastException}，而栈指向原版类「少实现了一个方法」。
     * 只按模组算需求，会让「没有模组」或「这组模组没用到该接口」时把加载器自己要用的接口也一并关掉。
     *
     * <p>只扫一次（结果缓存）。代码源是目录（开发态）或 jar（发行态），两种都要认。
     */
    public static Set<String> ownCodeReferences() {
        Set<String> cached = OWN_REFERENCES;
        if (cached != null) {
            return cached;
        }
        synchronized (UpstreamPatchDemand.class) {
            if (OWN_REFERENCES != null) {
                return OWN_REFERENCES;
            }
            Set<String> refs = new LinkedHashSet<>();
            try {
                java.net.URL location = UpstreamPatchDemand.class.getProtectionDomain().getCodeSource().getLocation();
                Path self = Path.of(location.toURI());
                Scan scan = new Scan();
                if (java.nio.file.Files.isDirectory(self)) {
                    try (var paths = java.nio.file.Files.walk(self)) {
                        for (Path file : (Iterable<Path>) paths::iterator) {
                            if (!file.toString().endsWith(".class") || file.toString().contains("module-info")) {
                                continue;
                            }
                            scanClass(java.nio.file.Files.readAllBytes(file), file.toString(), scan);
                        }
                    }
                } else {
                    scanJar(self, self.getFileName().toString(), scan, 0);
                }
                refs.addAll(scan.referencedClasses);
            } catch (java.io.IOException | java.net.URISyntaxException unreadable) {
                // 读不到自己的字节 = 无法判断「加载器要什么」：抛，不静默当成「一个都不需要」。
                throw new IllegalStateException("UPSTREAM_PATCH_SELF_SCAN_FAILED: " + unreadable, unreadable);
            }
            OWN_REFERENCES = Set.copyOf(refs);
            HostJournal.out().println("UPSTREAM_PATCH self-scan classes-referenced=" + OWN_REFERENCES.size()
                    + " note=加载器自己的垫片引用到的类型（接口注入的需求来源之一）");
            return OWN_REFERENCES;
        }
    }

    private static volatile Set<String> OWN_REFERENCES;

    /**
     * 扫这批制品，算出「谁需要哪条补丁」。
     *
     * @param modJars 本次计划里每件制品的 jar 路径（传不进来时调用方给空表，那就是「没人需要」）
     */
    public static Plan plan(List<Path> modJars) {
        Map<String, Site> sites = new LinkedHashMap<>();
        List<Refusal> refusals = new ArrayList<>();
        Set<String> referencedClasses = new LinkedHashSet<>();
        Set<String> referencedMembers = new LinkedHashSet<>();
        for (Path jar : modJars) {
            Scan scan = new Scan();
            scanJar(jar, jar.getFileName().toString(), scan, 0);
            sites.putAll(scan.sites);
            refusals.addAll(scan.conflicts());
            referencedClasses.addAll(scan.referencedClasses);
            referencedMembers.addAll(scan.referencedMembers);
        }
        return new Plan(new ArrayList<>(sites.values()), refusals, referencedClasses, referencedMembers);
    }

    /** 一次扫描的累积结果：同一处证据只留第一条（重复的需求不该让日志翻倍）。 */
    private static final class Scan {
        private final Map<String, Site> sites = new LinkedHashMap<>();
        /** 制品引用到的官方类名（内部名）与 {@code 类#成员}：按需 AT 的判据。 */
        private final Set<String> referencedClasses = new LinkedHashSet<>();
        private final Set<String> referencedMembers = new LinkedHashSet<>();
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
                if (superName != null) {
                    scan.referencedClasses.add(superName);
                }
                if (interfaces != null) {
                    scan.referencedClasses.addAll(List.of(interfaces));
                }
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
                        // 按需 AT 的判据：官方类名（模组里就是 mojmap 名）+ SRG 成员名，正是上游 cfg 的写法。
                        scan.referencedClasses.add(owner);
                        scan.referencedMembers.add(owner + "#" + name);
                        for (UpstreamPatchTable.Entry entry : UpstreamPatchTable.entries()) {
                            if (!entry.targetHostClass().equals(owner)) {
                                continue;
                            }
                            String wanted = entry.member().isEmpty() ? "" : entry.member().split("\\(")[0];
                            boolean hits = switch (entry.kind()) {
                                case MEMBER_ACCESS, STATIC_MEMBER -> !wanted.isEmpty() && wanted.equals(name);
                                case CLASS_ACCESS -> true;
                                case BEHAVIOR -> false;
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
