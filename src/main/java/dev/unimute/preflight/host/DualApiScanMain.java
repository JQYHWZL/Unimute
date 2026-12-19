package dev.unimute.preflight.host;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Objects;
import java.util.Enumeration;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 同一制品里的**双子 API**检测：对同一个领域同时引用两个加载器家族的 API。
 *
 * <p>判据（主导者 2026-11-30 定，安全优先）：
 *
 * <ol>
 *   <li>只引一族 → 正常；</li>
 *   <li>引两族，且能<b>证明</b>两族引用落在互斥的加载器身份判定分支里 → 放行 + 记一行；</li>
 *   <li>证明不了 → {@code CROSS_PLATFORM_API_CONFLICT} 拒绝；判不出分支一律按拒绝走。</li>
 * </ol>
 *
 * <p>「能证明」的具体形态：**同一个方法内**，两族引用都出现在同一次加载器身份判定（{@code Platform.isForge()} /
 * {@code FabricLoader.getModId()} / {@code Loader.isModLoaded(…)} 一类）调用之后，且该方法里存在条件跳转。
 * 只判「这个制品里出现过 {@code Platform.isForge}」是不够的——那等于没有判据，还会把正常的跨平台模组全拒。
 *
 * <p>先只做检测与结论，不做桥接。
 */
public final class DualApiScanMain {

    /**
     * 一个领域的两族（或更多）API 包前缀。前缀是内部名形态。
     *
     * <p>四张表按真实语料逐个核对过（37 件 / 38 个 jar，`r13/corpus`），括号里是实际引用该前缀的类数：
     * 能量 `team/reborn/energy/`(20) + `net/minecraftforge/energy/`(5)；流体 `team/reborn/fluid/`(0) +
     * `net/minecraftforge/fluids/`(187)；物品存储 `net/fabricmc/fabric/api/transfer/`(266) +
     * `net/minecraftforge/items/`(360)；网络包 `net/fabricmc/fabric/api/networking/`(20) +
     * `net/minecraftforge/network/`(420)。
     *
     * <p>两处必须写明：① 物品存储原本抄了一行 `team/reborn/fluids/` 进来，语料里 0 个类引用它，
     * 那是抄写缺陷，已删——族表里多一个不存在的包不会误判（前缀匹配不上），但它会让「这族被谁证明过」
     * 变成一句假话；② neoforge 四行与 `team/reborn/fluid/` 在语料里引用数都是 0，
     * 也就是**没有任何真实制品证明过它们**，它们的正确性只有合成对照，别在报表里把它们算成「已验证」。
     */
    private record Domain(String name, List<Family> families) {}

    private record Family(String loader, String prefix) {}

    private static final List<Domain> DOMAINS = List.of(
            new Domain(
                    "能量",
                    List.of(
                            new Family("fabric", "team/reborn/energy/"),
                            new Family("forge", "net/minecraftforge/energy/"),
                            new Family("neoforge", "net/neoforged/neoforge/energy/"))),
            new Domain(
                    "流体",
                    List.of(
                            new Family("fabric", "team/reborn/fluid/"),
                            new Family("forge", "net/minecraftforge/fluids/"),
                            new Family("neoforge", "net/neoforged/neoforge/fluids/"))),
            new Domain(
                    "物品存储",
                    List.of(
                            new Family("fabric", "net/fabricmc/fabric/api/transfer/"),
                            new Family("forge", "net/minecraftforge/items/"),
                            new Family("neoforge", "net/neoforged/neoforge/items/"))),
            new Domain(
                    "网络包",
                    List.of(
                            new Family("fabric", "net/fabricmc/fabric/api/networking/"),
                            new Family("forge", "net/minecraftforge/network/"),
                            new Family("neoforge", "net/neoforged/neoforge/network/"))));

    /** 加载器身份判定的「是哪个加载器」调用：这些出现之后，引用才可能被认为是分支隔开的。 */
    private static final List<String> IDENTITY_PREDICATES = List.of(
            "isForge",
            "isNeoForge",
            "isFabric",
            "isModLoaded",
            "getModContainer",
            "getInstance",
            "getModId");

    /** 判不出「互斥分支」那一档的退出码：与 {@code LoaderMain#EXIT_REFUSED} 同一个数。 */
    static final int EXIT_REFUSED = 1;

    /** 双开且证不出互斥分支时的拒绝码。常量引用，不写裸串（裸串在报表里会被算成「未登记码」）。 */
    static final String CROSS_PLATFORM_CODE = dev.unimute.failure.Refusals.CROSS_PLATFORM_API_CONFLICT;

    private static final String FAIL_ON_REFUSAL_FLAG = "--fail-on-refusal";

    private DualApiScanMain() {}

    public static void main(String[] args) throws IOException {
        System.exit(run(args, System.out));
    }

    /**
     * 跑一遍扫描并输出结论。报告与判决分两档：
     *
     * <ul>
     *   <li>默认是**报告**：逐件一行证据、退出码恒 0——语料扫描要的是读数，不该因为一件制品挂掉整批；</li>
     *   <li>{@code --fail-on-refusal} 是**判决**：只要有一件被拒，就以 {@value #EXIT_REFUSED} 结束。</li>
     * </ul>
     *
     * <p>为什么必须有判决这一档：这个工具的结论此前只是一行 {@code refused=N} 的计数，
     * {@link dev.unimute.failure.Refusals#CROSS_PLATFORM_API_CONFLICT} 因此从来没有产出点——
     * 「扫出来了」与「按这个码拒绝了」是两件事，只有后者能被报表按码聚合到。
     */
    static int run(String[] args, java.io.PrintStream out) throws IOException {
        boolean failOnRefusal = false;
        List<Path> jars = new ArrayList<>();
        for (String arg : args) {
            if (FAIL_ON_REFUSAL_FLAG.equals(arg)) {
                failOnRefusal = true;
                continue;
            }
            try (var stream = Files.walk(Path.of(arg))) {
                stream.filter(path -> path.toString().endsWith(".jar")).sorted().forEach(jars::add);
            }
        }
        int artifacts = 0;
        int dual = 0;
        int proven = 0;
        int refused = 0;
        int single = 0;
        int noFamily = 0;
        TreeMap<String, List<String>> rows = new TreeMap<>();
        List<String> refusals = new ArrayList<>();
        for (Path jar : jars) {
            artifacts++;
            Scan scan = scan(jar);
            if (scan.familiesByDomain().isEmpty()) {
                noFamily++;
                continue;
            }
            boolean artifactDual = false;
            boolean artifactProven = true;
            for (Map.Entry<String, TreeSet<String>> entry : scan.familiesByDomain().entrySet()) {
                TreeSet<String> loaders = new TreeSet<>();
                for (String key : entry.getValue()) {
                    loaders.add(key.substring(0, key.indexOf('|')));
                }
                if (loaders.size() < 2) {
                    continue;
                }
                artifactDual = true;
                boolean domainProven = scan.proven(entry.getKey(), loaders);
                artifactProven &= domainProven;
                rows.computeIfAbsent(jar.getFileName().toString(), ignored -> new ArrayList<>())
                        .add((domainProven ? "DUAL_API_PROVEN_BRANCH" : "DUAL_API_ARTIFACT")
                                + "\tdomain=" + entry.getKey()
                                + "\tloaders=" + String.join(",", loaders)
                                + "\tcounters=" + scan.counters(entry.getKey(), loaders)
                                + "\tevidence=" + String.join(";", entry.getValue()));
                if (!domainProven) {
                    // 判不出的那一档就是拒绝：没有码的「扫出来了」在报表里查不到任何一件。
                    refusals.add(refusalLine(jar, entry.getKey(), loaders, entry.getValue(),
                            scan.counters(entry.getKey(), loaders)));
                }
            }
            if (artifactDual) {
                dual++;
                if (artifactProven) {
                    proven++;
                } else {
                    refused++;
                }
            } else {
                single++;
            }
        }
        out.println("artifacts=" + artifacts
                + " dual=" + dual
                + " proven=" + proven
                + " refused=" + refused
                + " single-family=" + single
                + " no-family=" + noFamily
                + " skipped=0 reasons:none");
        for (Map.Entry<String, List<String>> entry : rows.entrySet()) {
            for (String line : entry.getValue()) {
                out.println(entry.getKey() + " :: " + line);
            }
        }
        for (String refusal : refusals) {
            out.println(refusal);
        }
        out.println("refusals=" + refusals.size()
                + (refusals.isEmpty() ? "" : " code=" + CROSS_PLATFORM_CODE));
        return failOnRefusal && !refusals.isEmpty() ? EXIT_REFUSED : 0;
    }

    /**
     * 一份制品的拒绝行清单：脚本与用例共用这一个入口，不各自拼一份措辞。
     *
     * <p>空表 = 这件制品要么只引一族，要么两族引用能被证明落在互斥分支里（跨平台模组的正常形态）。
     */
    static List<String> refusals(Path jar) throws IOException {
        Scan scan = scan(jar);
        List<String> refusals = new ArrayList<>();
        for (Map.Entry<String, TreeSet<String>> entry : scan.familiesByDomain().entrySet()) {
            TreeSet<String> loaders = new TreeSet<>();
            for (String key : entry.getValue()) {
                loaders.add(key.substring(0, key.indexOf('|')));
            }
            if (loaders.size() < 2 || scan.proven(entry.getKey(), loaders)) {
                continue;
            }
            refusals.add(refusalLine(jar, entry.getKey(), loaders, entry.getValue(),
                    scan.counters(entry.getKey(), loaders)));
        }
        return refusals;
    }

    /**
     * 一份制品、一个领域的拒绝行：{@code REFUSED <码>: artifact=… domain=… loaders=… representatives=…}。
     *
     * <p>取证三样缺一不可（{@link dev.unimute.failure.Refusals#CROSS_PLATFORM_API_CONFLICT} 的正文就是这条规矩）：
     * 制品名、领域名、每一族的**代表类名**；再加一行「我们查了什么」（{@code counters=}、{@code judged=}），
     * 否则读日志的人分不清「判过、证不出来」与「根本没查」。
     */
    private static String refusalLine(
            Path jar, String domain, java.util.Set<String> loaders, java.util.Set<String> evidence, String counters) {
        StringBuilder representatives = new StringBuilder();
        for (String loader : loaders) {
            String sample = evidence.stream()
                    .filter(key -> key.startsWith(loader + "|"))
                    .map(key -> key.split("\\|", 2)[1])
                    .findFirst()
                    .orElse("<none>");
            if (representatives.length() > 0) {
                representatives.append(',');
            }
            representatives.append(loader).append(':').append(sample);
        }
        return "REFUSED " + CROSS_PLATFORM_CODE + ": artifact=" + jar.getFileName()
                + " domain=" + domain
                + " loaders=" + String.join(",", loaders)
                + " representatives=" + representatives
                + " counters=" + counters
                + " judged=两族引用是否都落在同一次加载器身份判定分支之后（after-identity-branch vs flat）"
                + " —— 证不出互斥分支，按安全优先拒绝";
    }

    /**
     * 一次扫描的证据。
     *
     * @param afterBranch 每个 {@code 领域|加载器} 在「见过身份判定 + 有条件跳转」之后出现过的指令级引用数
     * @param flat        每个 {@code 领域|加载器} 平铺出现的指令级引用数（没有任何分支隔开）
     */
    private record Scan(
            Map<String, TreeSet<String>> familiesByDomain,
            Map<String, Integer> afterBranch,
            Map<String, Integer> flat) {

        /**
         * 能否证明「两族引用被同一个加载器身份判定分支隔开」。
         *
         * <p>判据两条同时成立：<b>每一族</b>都至少有一条引用落在身份判定分支之后；且**没有**任何一族留下
         * 平铺的引用（平铺即「这个制品在没判身份的情况下就碰了两族」，那正是要拒的形态）。
         * 任何一条不满足就按「未区分」拒绝——宽窄之争一律按安全裁。
         */
        /** 每个加载器的两支计数，写进证据行：拒绝时必须能一眼看出是哪一族、缺的是「分支」还是「干净」。 */
        String counters(String domain, java.util.Set<String> loaders) {
            StringBuilder text = new StringBuilder();
            for (String loader : loaders) {
                if (text.length() > 0) {
                    text.append(',');
                }
                text.append(loader)
                        .append(":after=")
                        .append(afterBranch.getOrDefault(domain + "|" + loader, 0))
                        .append(" flat=")
                        .append(flat.getOrDefault(domain + "|" + loader, 0));
            }
            return text.toString();
        }

        boolean proven(String domain, java.util.Set<String> loaders) {
            if (loaders.size() < 2) {
                return false;
            }
            for (String loader : loaders) {
                if (afterBranch.getOrDefault(domain + "|" + loader, 0) == 0) {
                    return false;
                }
                if (flat.getOrDefault(domain + "|" + loader, 0) > 0) {
                    return false;
                }
            }
            return true;
        }
    }

    private static Scan scan(Path jar) throws IOException {
        int skippedEntries = 0;
        Map<String, TreeSet<String>> byDomain = new TreeMap<>();
        Map<String, Integer> afterBranch = new TreeMap<>();
        Map<String, Integer> flat = new TreeMap<>();
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                if (!entry.getName().endsWith(".class")) {
                    skippedEntries++;
                    continue;
                }
                byte[] bytes = zip.getInputStream(entry).readAllBytes();
                collect(bytes, byDomain, afterBranch, flat);
            }
        }
        System.out.println("scan " + jar.getFileName() + ": entries.skipped=" + skippedEntries
                + " reasons:not-a-class");
        return new Scan(byDomain, afterBranch, flat);
    }

    private static void collect(
            byte[] bytes,
            Map<String, TreeSet<String>> byDomain,
            Map<String, Integer> afterBranch,
            Map<String, Integer> flat) {
        new ClassReader(bytes).accept(
                new ClassVisitor(Opcodes.ASM9) {
                    private String owner = "";

                    @Override
                    public void visit(int version, int access, String name, String signature, String superName, String[] interfaces) {
                        owner = name;
                        record(name, "class-self", byDomain, afterBranch, flat, owner, null);
                        record(superName, "super", byDomain, afterBranch, flat, owner, null);
                        if (interfaces != null) {
                            for (String itf : interfaces) {
                                record(itf, "implements", byDomain, afterBranch, flat, owner, null);
                            }
                        }
                    }

                    @Override
                    public FieldVisitor visitField(int access, String name, String descriptor, String signature, Object value) {
                        recordDescriptor(descriptor, byDomain, afterBranch, flat, owner, "field " + name);
                        return null;
                    }

                    @Override
                    public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                        String method = owner + "#" + name;
                        recordDescriptor(descriptor, byDomain, afterBranch, flat, method, "signature");
                        return new MethodVisitor(Opcodes.ASM9) {
                            private boolean seenIdentityCall;
                            private boolean seenJump;

                            @Override
                            public void visitTypeInsn(int opcode, String type) {
                                record(type, "new/checkcast", byDomain, afterBranch, flat, method, state());
                            }

                            @Override
                            public void visitFieldInsn(int opcode, String ownerName, String fieldName, String fieldDescriptor) {
                                record(ownerName, "get/put " + fieldName, byDomain, afterBranch, flat, method, state());
                                recordDescriptor(fieldDescriptor, byDomain, afterBranch, flat, method, "field-type");
                            }

                            @Override
                            public void visitMethodInsn(
                                    int opcode, String ownerName, String name2, String methodDescriptor, boolean isInterface) {
                                if (IDENTITY_PREDICATES.contains(name2)) {
                                    seenIdentityCall = true;
                                }
                                record(ownerName, "call " + name2, byDomain, afterBranch, flat, method, state());
                                recordDescriptor(methodDescriptor, byDomain, afterBranch, flat, method, "arg-type");
                            }

                            @Override
                            public void visitJumpInsn(int opcode, Label label) {
                                seenJump = true;
                            }

                            @Override
                            public void visitTableSwitchInsn(int min, int max, Label dflt, Label... labels) {
                                seenJump = true;
                            }

                            @Override
                            public void visitLookupSwitchInsn(Label dflt, int[] keys, Label[] labels) {
                                seenJump = true;
                            }

                            private String state() {
                                return seenIdentityCall && seenJump ? "after-identity-branch" : "flat";
                            }
                        };
                    }
                },
                ClassReader.SKIP_FRAMES);
    }

    private static void recordDescriptor(
            String descriptor,
            Map<String, TreeSet<String>> byDomain,
            Map<String, Integer> afterBranch,
            Map<String, Integer> flat,
            String where,
            String note) {
        int index = 0;
        while (descriptor != null && index < descriptor.length()) {
            if (descriptor.charAt(index) == 'L') {
                int end = descriptor.indexOf(';', index);
                if (end < 0) {
                    return;
                }
                record(descriptor.substring(index + 1, end), note, byDomain, afterBranch, flat, where, null);
                index = end + 1;
                continue;
            }
            index++;
        }
    }

    /**
     * 记一次引用。
     *
     * @param state {@code after-identity-branch} 表示这次引用出现在「见过身份判定调用 + 存在条件跳转」之后，
     *              是「分支隔开」这一判据唯一的证据形态；{@code null} 表示这条记录来自签名/继承，不参与分支判定
     */
    private static void record(
            String internalName,
            String note,
            Map<String, TreeSet<String>> byDomain,
            Map<String, Integer> afterBranch,
            Map<String, Integer> flat,
            String where,
            String state) {
        // ASM 的 MethodInsnNode.owner 按约定不会是 null；真为 null 说明调用方的归属算错了。
        // 这里抛而不是 return：静默跳过会让扫描少计一条引用，「这一类没有调用方」就成了假结论。
        Objects.requireNonNull(internalName, "被调用方的内部名不得为空：ASM 的 owner 不会是 null，空值只可能是归属算错");
        for (Domain domain : DOMAINS) {
            for (Family family : domain.families()) {
                if (!internalName.startsWith(family.prefix())) {
                    continue;
                }
                byDomain.computeIfAbsent(domain.name(), ignored -> new TreeSet<>())
                        .add(family.loader() + "|" + internalName + "|" + where + "|" + note);
                if (state != null) {
                    String key = domain.name() + "|" + family.loader();
                    if (state.equals("after-identity-branch")) {
                        afterBranch.merge(key, 1, Integer::sum);
                    } else {
                        flat.merge(key, 1, Integer::sum);
                    }
                }
            }
        }
    }

    /** 产物的 sha（内容寻址用；本轮只打印，不写文件）。 */
    private static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException missing) {
            throw new IllegalStateException("JVM 没有 SHA-256", missing);
        }
    }

    /** 便于从脚本里跑：把一个 jar 的扫描结论写成一行（供验收对账）。 */
    public static String describe(Path jar) throws IOException {
        Scan scan = scan(jar);
        StringBuilder text = new StringBuilder(jar.getFileName().toString());
        for (Map.Entry<String, TreeSet<String>> entry : scan.familiesByDomain().entrySet()) {
            text.append(' ').append(entry.getKey()).append('=').append(entry.getValue().size());
        }
        return text.toString();
    }
}
