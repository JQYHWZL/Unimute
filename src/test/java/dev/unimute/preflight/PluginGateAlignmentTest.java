package dev.unimute.preflight;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.CapabilityGapCodes;
import dev.unimute.failure.Refusals;
import dev.unimute.host.HostClassLoader;
import dev.unimute.host.InjectionWiring;
import dev.unimute.host.early.MixinPluginHost;
import dev.unimute.inject.PluginMixinGate;
import dev.unimute.ir.UmIr;
import dev.unimute.testsupport.IrFixtures;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 「计划里有的 = 注入里做的」：同一份输入下，静态计划的 mixin 集合与真的进了注入的 mixin 集合逐条相等。
 *
 * <h2>这条用例在证什么</h2>
 *
 * <p>此前预检的插件判据是「配置里写了 {@code plugin}」，而装配期其实真的问过插件。两处判据一个猜、一个问，
 * 于是出现两个方向的错：插件否决的 mixin 留在计划里（计划多、注人少），插件放行的被记成「判不了／按条件
 * 适用跳过」（计划少、注入多）。读报表的人没法分辨那是少做还是少记。
 *
 * <p>这里不写「我认为该怎么判」，而是把<b>两个产物</b>摆在一起比：
 *
 * <ul>
 *   <li>计划侧：{@link MixinPreflight#check} 出来的 {@code Plan.bySlot()} 里出现了哪些 mixin；</li>
 *   <li>注入侧：{@link InjectionWiring#apply} 之后台账里出现了哪些 mixin（进了注入的东西才有台账行）。</li>
 * </ul>
 *
 * <p>差集必须为空，两个方向都算——只比一个方向的话，「计划多一条」与「注入少一条」会互相掩盖。
 *
 * <h2>三档各一条反例</h2>
 *
 * <ol>
 *   <li>插件否决的那条：计划里不许出现，注入里也不许出现；</li>
 *   <li>插件放行的那条：计划里必须在，注入里也必须在（同一次运行里与 1 对照，唯一变量是插件的答案）；</li>
 *   <li>插件抛出（判不了）：默认宽容时两边都在，{@code --strict} 下两边都不在——宽容与严格的差别只在这一档。</li>
 * </ol>
 *
 * <p>插件夹具由 ASM 现场生成：插件「说不说」是字节码里的真事实，不依赖测试自己的判断逻辑（用替身实现
 * 插件接口等于拿我们的判据验我们的判据）。注入侧用的是产品的那条路（{@code InjectionWiring.apply}），
 * 不是测试专用的镜像入口。
 */
class PluginGateAlignmentTest {

    private static final String HOST_INTERNAL = "net/example/HostWidget";
    private static final String HOST_CLASS = "net.example.HostWidget";
    private static final String SECOND_INTERNAL = "net/example/SecondWidget";
    private static final String SECOND_CLASS = "net.example.SecondWidget";
    private static final String MEMBER = "marker()Ljava/lang/String;";
    private static final String CONFIG = "probemod.mixins.json";
    private static final String PACKAGE = "com.example.mixin";
    private static final String ARTIFACT = "probemod.jar";
    private static final String PLUGIN = "com.example.plugin.ProbePlugin";
    private static final String ALLOWED_MIXIN = PACKAGE + ".AllowedMixin";
    private static final String VETOED_MIXIN = PACKAGE + ".VetoedMixin";
    private static final Set<String> OUR_MIXINS = Set.of(ALLOWED_MIXIN, VETOED_MIXIN);

    @Test
    void aVetoedMixinIsInNeitherThePlanNorTheInjection(@TempDir Path directory) throws IOException {
        Fixture fixture = fixture(directory, Plugin.vetoing(VETOED_MIXIN, null));
        MixinPreflight.Plan plan = plan(fixture, false);
        InjectionWiring.Applied applied = injection(fixture);

        assertEquals(
                Set.of(ALLOWED_MIXIN),
                plannedMixins(plan),
                "插件放行的进计划、否决的不进：计划里应当只剩放行那一条");
        assertEquals(
                Set.of(ALLOWED_MIXIN),
                injectedMixins(applied),
                "否决的那条不许进注入；放行的那条必须在——唯一变量是插件的答案");
        assertNoDifference(plan, applied);

        assertEquals(1, plan.pluginVetoed(), "否决要能数出来：0 会让「判据没生效」看起来像「插件没否决」");
        assertEquals(1, plan.pluginAllowed(), "放行也要能数出来，否则「问了」与「没问」分不开");
        assertTrue(plan.pluginGated().isEmpty(), "插件答了的配置不许再记成「判不了的视野债」");

        String vetoLine = evidenceOf(plan, PluginMixinGate.State.VETOED);
        assertTrue(vetoLine.contains("state=VETOED"), "否决要留一行依据: " + vetoLine);
        assertTrue(vetoLine.contains(VETOED_MIXIN), "那一行要点名是哪条 mixin: " + vetoLine);
        assertTrue(vetoLine.contains(CONFIG), "那一行要能回到源配置: " + vetoLine);
        assertEquals(
                List.of(VETOED_MIXIN + "#" + CONFIG),
                plan.pluginVetoedNames(),
                "摘要行要点得出被否决的是谁：只给一个数，读日志的人无法判断该不该相信它");
        assertTrue(
                plan.pluginGatedUnknownLine().contains("plugin.allowed=1 vetoed=1 undecidable=0"),
                "启动摘要里要同时看到放行与否决两档: " + plan.pluginGatedUnknownLine());
    }

    @Test
    void anAllowedMixinIsInBothThePlanAndTheInjection(@TempDir Path directory) throws IOException {
        Fixture fixture = fixture(directory, Plugin.allowing());
        MixinPreflight.Plan plan = plan(fixture, false);
        InjectionWiring.Applied applied = injection(fixture);

        assertEquals(
                Set.of(ALLOWED_MIXIN, VETOED_MIXIN),
                plannedMixins(plan),
                "插件全放行时两条都在计划里");
        assertEquals(Set.of(ALLOWED_MIXIN, VETOED_MIXIN), injectedMixins(applied), "插件全放行时两条都进注入");
        assertNoDifference(plan, applied);
        assertEquals(2, plan.pluginAllowed(), "两条放行都要能数出来");
        assertEquals(0, plan.pluginVetoed(), "没有否决时不许出现否决");
        assertEquals(
                evidenceOf(plan, PluginMixinGate.State.ALLOWED).contains("state=ALLOWED"),
                true,
                "放行也要留一行依据：「放行了」与「根本没问过」在报表上长得一样");
    }

    @Test
    void aMixinVetoedOnOnlyOneOfItsTargetsStaysOutOnBothSides(@TempDir Path directory) throws IOException {
        Fixture fixture = fixture(directory, Plugin.vetoing(null, SECOND_CLASS), null, true);
        MixinPreflight.Plan plan = plan(fixture, false);
        InjectionWiring.Applied applied = injection(fixture);

        assertEquals(
                Set.of(ALLOWED_MIXIN),
                plannedMixins(plan),
                "插件只否决了那条 mixin 的其中一个目标时，装配层也整条不应用（注入单位是整类）："
                        + "计划必须与它一致，否则计划里留着一条注入、注入里没有它。放行的那条不受影响");
        assertEquals(Set.of(ALLOWED_MIXIN), injectedMixins(applied), "整条不应用：被部分否决的那条两侧都不许有");
        assertNoDifference(plan, applied);

        String vetoLine = evidenceOf(plan, PluginMixinGate.State.VETOED);
        assertTrue(
                vetoLine.contains(MixinPluginHost.PARTIAL_TARGET_VETO),
                "「只否决了一部分」必须带码留痕，否则读的人不知道这是我们的做不到还是插件的答案: " + vetoLine);
        assertTrue(vetoLine.contains("做不到按目标拆"), "理由要说人话: " + vetoLine);
    }

    @Test
    void aThrowingPluginIsLenientByDefaultAndStrictUnderStrict(@TempDir Path directory) throws IOException {
        Fixture fixture = fixture(directory, Plugin.throwingOnLoad());

        MixinPreflight.Plan lenient = plan(fixture, false);
        assertEquals(
                Set.of(ALLOWED_MIXIN, VETOED_MIXIN),
                plannedMixins(lenient),
                "判不了时的默认是宽容（上游：没有插件就没有门），计划照收，但必须带码");
        assertEquals(2, lenient.pluginUndecidable(), "判不了的条数要能数出来");
        assertEquals(1, lenient.pluginGated().size(), "一份判不了的配置一行 UNKNOWN");
        assertTrue(
                lenient.pluginGated().get(0).detail().contains(MixinPluginHost.THREW),
                "那一行要带插件宿主给出的具体码（否则「没问」与「问了没答上来」分不开）: "
                        + lenient.pluginGated().get(0).detail());
        assertEquals(
                Set.of(ALLOWED_MIXIN, VETOED_MIXIN),
                injectedMixins(injection(fixture)),
                "宽容档下注入侧照常应用：计划与注入在同一支上");
        assertNoDifference(lenient, injection(fixture));

        MixinPreflight.Plan strict = plan(fixture, true);
        assertEquals(
                Set.of(),
                plannedMixins(strict),
                "--strict 下判不了的不进计划：上游此时是硬失败，玩家要严格就必须与上游同一支");
        assertNoDifference(strict, injection(fixture, true));
    }

    @Test
    void aVetoedMixinWhoseTargetIsAbsentDoesNotRefuseTheArtifact(@TempDir Path directory) throws IOException {
        Fixture fixture = fixture(directory, Plugin.vetoing(VETOED_MIXIN, null), "net.example.AbsentTarget");
        MixinPreflight.Result result = new MixinPreflight()
                .check(List.of(fixture.mod()), absentRegistry("net.example.AbsentTarget"), fixture.verdicts(false));

        MixinPreflight.Plan plan = assertInstanceOf(
                        MixinPreflight.Result.Accepted.class,
                        result,
                        "插件否决的那条 mixin 上游根本不会应用，它的目标不在不是这件制品的问题")
                .plan();
        assertEquals(
                Set.of(ALLOWED_MIXIN),
                plannedMixins(plan),
                "否决的那条就连它的目标缺失也不许进拒绝桶——它根本不参与加载");

        MixinPreflight.Result withoutGate = new MixinPreflight()
                .check(List.of(fixture.mod()), absentRegistry("net.example.AbsentTarget"));
        assertInstanceOf(
                MixinPreflight.Result.Refused.class,
                withoutGate,
                "反例方向：同一份输入，没有插件答案时照旧按「必需目标缺席」拒——宽松只在插件真的否决时发生");
    }

    // ------------------------------------------------------------------ 断言：计划集合 vs 注入集合

    /** 计划里出现的 mixin：{@code bySlot} 的每条占用声明的 {@code declaredBy}。 */
    private static Set<String> plannedMixins(MixinPreflight.Plan plan) {
        Set<String> mixins = new TreeSet<>();
        for (List<MixinPreflight.SlotClaim> claims : plan.bySlot().values()) {
            for (MixinPreflight.SlotClaim claim : claims) {
                mixins.add(claim.declaredBy());
            }
        }
        return mixins;
    }

    /** 注入里出现的 mixin：台账里以它为名的行——没交给注入的 mixin 不会有任何台账行。 */
    private static Set<String> injectedMixins(InjectionWiring.Applied applied) {
        Set<String> mixins = new TreeSet<>();
        for (dev.unimute.inject.InjectionEngine.LedgerEntry entry : applied.ledger()) {
            if (OUR_MIXINS.contains(entry.mixinClass())) {
                mixins.add(entry.mixinClass());
            }
        }
        return mixins;
    }

    /**
     * 两个方向的差集都必须为空。
     *
     * <p>只报一侧会掩盖另一侧：{@code 计划 − 注入} 是「计划说有、其实没做」（台账虚报），
     * {@code 注入 − 计划} 是「做了却不进计划」（trace 与注册表漏项）。这两句是同一件事的两面，
     * 所以断言里两个差集一起报。
     */
    private static void assertNoDifference(MixinPreflight.Plan plan, InjectionWiring.Applied applied) {
        Set<String> planned = plannedMixins(plan);
        Set<String> injected = injectedMixins(applied);
        Set<String> onlyPlanned = new TreeSet<>(planned);
        onlyPlanned.removeAll(injected);
        Set<String> onlyInjected = new TreeSet<>(injected);
        onlyInjected.removeAll(planned);
        assertEquals(Set.of(), onlyPlanned, "计划里有、注入里没有：" + onlyPlanned);
        assertEquals(Set.of(), onlyInjected, "注入里有、计划里没有：" + onlyInjected);
        assertEquals(planned, injected, "计划集合必须与注入集合逐条相等");
    }

    private static String evidenceOf(MixinPreflight.Plan plan, PluginMixinGate.State state) {
        List<String> lines = new ArrayList<>();
        for (PluginMixinGate.Decision decision : plan.pluginDecisions()) {
            if (decision.state() == state) {
                lines.add(decision.evidenceLine());
            }
        }
        assertFalse(lines.isEmpty(), state + " 这一档没有任何逐条依据");
        return lines.get(0);
    }

    // ------------------------------------------------------------------ 夹具

    private record Fixture(Path hostJar, Path modJar, UmIr.Mod mod, Map<String, Path> jars) {

        PluginMixinGate.Verdicts verdicts(boolean strict) {
            return PluginMixinGate.evaluate(List.of(mod), jars, strict);
        }
    }

    private static MixinPreflight.Plan plan(Fixture fixture, boolean strict) {
        MixinPreflight.Result result = new MixinPreflight()
                .check(List.of(fixture.mod()), resolvedRegistry(), fixture.verdicts(strict));
        return assertInstanceOf(MixinPreflight.Result.Accepted.class, result, "目标都可解析，不该拒").plan();
    }

    private static InjectionWiring.Applied injection(Fixture fixture) throws IOException {
        return injection(fixture, false);
    }

    /**
     * 走产品那条注入路径。
     *
     * <p>{@link MixinPluginHost} 的台账是本次装配的静态证据（跨启动不许串），所以每次先清。
     */
    private static InjectionWiring.Applied injection(Fixture fixture, boolean strict) throws IOException {
        MixinPluginHost.resetEvidence();
        return InjectionWiring.apply(
                List.of(fixture.mod()),
                fixture.jars(),
                HostClassLoader.readClasses(fixture.hostJar()),
                dev.unimute.inject.TypeAssignability.NONE,
                strict);
    }

    private static Fixture fixture(Path directory, Plugin plugin) throws IOException {
        return fixture(directory, plugin, null, false);
    }

    /**
     * @param absentTarget 非空时，这条目标类换成一个「宿主里没有」的名字（用于验「否决之后不再因它拒」）
     */
    private static Fixture fixture(Path directory, Plugin plugin, String absentTarget) throws IOException {
        return fixture(directory, plugin, absentTarget, false);
    }

    /**
     * @param secondTargetOnVetoed 被否决那条 mixin 多声明一个目标：用来验「只否决了一部分目标」那一档
     */
    private static Fixture fixture(
            Path directory, Plugin plugin, String absentTarget, boolean secondTargetOnVetoed) throws IOException {
        Path hostJar = jar(directory.resolve("host.jar"), Map.of(
                HOST_INTERNAL + ".class", widget(HOST_INTERNAL),
                SECOND_INTERNAL + ".class", widget(SECOND_INTERNAL)));
        String allowedTarget = HOST_CLASS;
        String vetoedTarget = absentTarget == null ? HOST_CLASS : absentTarget;
        Path modJar = jar(directory.resolve(ARTIFACT), Map.of(
                "fabric.mod.json",
                "{\"schemaVersion\":1,\"id\":\"probemod\",\"version\":\"1.0.0\"}"
                        .getBytes(StandardCharsets.UTF_8),
                internalOf(ALLOWED_MIXIN) + ".class", mixinClass(internalOf(ALLOWED_MIXIN), allowedTarget),
                internalOf(VETOED_MIXIN) + ".class",
                mixinClass(internalOf(VETOED_MIXIN), vetoedTarget),
                internalOf(PLUGIN) + ".class", plugin.bytes()));
        UmIr.MixinClass allowed = mixin(ALLOWED_MIXIN, List.of(allowedTarget), "/mixins/0");
        UmIr.MixinClass vetoed = mixin(
                VETOED_MIXIN,
                secondTargetOnVetoed ? List.of(vetoedTarget, SECOND_CLASS) : List.of(vetoedTarget),
                "/mixins/1");
        // 与三个转换器的产物同形：插件名同时写进 IR 字段与那条转换期事实（ignoredKeys）。
        // 只写后者时，装配层（按 IR 字段判）根本不会去问插件，计划与注入就会各走一条路——
        // 夹具若只写一条，验出来的「对齐」是假的。
        UmIr.MixinConfig config = new UmIr.MixinConfig(
                CONFIG,
                CONFIG,
                PACKAGE,
                true,
                UmIr.MixinConfig.DEFAULT_REQUIRED_COUNT,
                List.of("mixinConfig.plugin (=" + PLUGIN + ") (" + CONFIG + ")"),
                List.of(allowed, vetoed),
                new UmIr.Origin("FABRIC", CONFIG, "/mixins/0"),
                UmIr.MixinConfig.DEFAULT_PRIORITY,
                UmIr.MixinConfig.DEFAULT_PRIORITY,
                PLUGIN);
        UmIr.Mod mod = new UmIr.Mod(
                UmIr.VERSION,
                "FABRIC",
                UmIr.Side.BOTH,
                new UmIr.Artifact(ARTIFACT, "0".repeat(63) + "7", 2048L),
                new UmIr.Identity("probemod", "1.0.0", "probemod"),
                List.of(),
                List.of(config),
                List.of(),
                List.of());
        return new Fixture(hostJar, modJar, mod, Map.of(ARTIFACT, modJar));
    }

    private static UmIr.MixinClass mixin(String className, List<String> targetClasses, String pointer) {
        List<UmIr.InjectionTarget> targets = new ArrayList<>();
        for (String targetClass : targetClasses) {
            targets.add(IrFixtures.target(targetClass, MEMBER, UmIr.InjectionStrategy.INJECT));
        }
        return new UmIr.MixinClass(
                className, internalOf(className) + ".class", targets, new UmIr.Origin("FABRIC", CONFIG, pointer));
    }

    private static String internalOf(String dotted) {
        return dotted.replace('.', '/');
    }

    private static Path jar(Path jar, Map<String, byte[]> entries) throws IOException {
        Files.createDirectories(jar.getParent());
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(jar))) {
            for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
                out.putNextEntry(new ZipEntry(entry.getKey()));
                out.write(entry.getValue());
                out.closeEntry();
            }
        }
        return jar;
    }

    /** 宿主类：一个静态方法 {@code marker()}，就是注入目标。 */
    private static byte[] widget(String internalName) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, internalName, null, "java/lang/Object", null);
        MethodVisitor body = writer.visitMethod(
                Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "marker", "()Ljava/lang/String;", null, null);
        body.visitCode();
        body.visitLdcInsn("host");
        body.visitInsn(Opcodes.ARETURN);
        body.visitMaxs(0, 0);
        body.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** 一个 {@code @Mixin(targets=宿主)} 类，方法上挂一条标准的 {@code @Inject(at = @At("HEAD"))}。 */
    private static byte[] mixinClass(String internalName, String targetClass) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, internalName, null, "java/lang/Object", null);
        AnnotationVisitor mixin = writer.visitAnnotation("Lorg/spongepowered/asm/mixin/Mixin;", false);
        mixin.visit("targets", targetClass.replace('.', '/'));
        mixin.visitEnd();
        MethodVisitor handler = writer.visitMethod(
                Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC,
                "probe",
                "(Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;)V",
                null,
                null);
        AnnotationVisitor inject = handler.visitAnnotation("Lorg/spongepowered/asm/mixin/injection/Inject;", false);
        inject.visit("method", "marker()Ljava/lang/String;");
        AnnotationVisitor at = inject.visitAnnotation("at", "Lorg/spongepowered/asm/mixin/injection/At;");
        at.visit("value", "HEAD");
        at.visitEnd();
        inject.visitEnd();
        handler.visitCode();
        handler.visitInsn(Opcodes.RETURN);
        handler.visitMaxs(0, 0);
        handler.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** 现场生成一个 {@code IMixinConfigPlugin}：按「mixin 名」或「目标类名」否决，或让 {@code onLoad} 抛出。 */
    private record Plugin(String vetoMixin, String vetoTarget, boolean throwOnLoad) {

        static Plugin allowing() {
            return new Plugin(null, null, false);
        }

        static Plugin vetoing(String vetoMixin, String vetoTarget) {
            return new Plugin(vetoMixin, vetoTarget, false);
        }

        static Plugin throwingOnLoad() {
            return new Plugin(null, null, true);
        }

        byte[] bytes() {
            String internal = internalOf(PLUGIN);
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);
            writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, internal, null, "java/lang/Object",
                    new String[] {"org/spongepowered/asm/mixin/extensibility/IMixinConfigPlugin"});
            MethodVisitor init = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
            init.visitCode();
            init.visitVarInsn(Opcodes.ALOAD, 0);
            init.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
            init.visitInsn(Opcodes.RETURN);
            init.visitMaxs(0, 0);
            init.visitEnd();

            MethodVisitor onLoad = writer.visitMethod(Opcodes.ACC_PUBLIC, "onLoad", "(Ljava/lang/String;)V", null, null);
            onLoad.visitCode();
            if (throwOnLoad) {
                onLoad.visitTypeInsn(Opcodes.NEW, "java/lang/IllegalStateException");
                onLoad.visitInsn(Opcodes.DUP);
                onLoad.visitLdcInsn("probe plugin refuses to load");
                onLoad.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/IllegalStateException", "<init>",
                        "(Ljava/lang/String;)V", false);
                onLoad.visitInsn(Opcodes.ATHROW);
            }
            onLoad.visitInsn(Opcodes.RETURN);
            onLoad.visitMaxs(0, 0);
            onLoad.visitEnd();

            MethodVisitor should = writer.visitMethod(Opcodes.ACC_PUBLIC, "shouldApplyMixin",
                    "(Ljava/lang/String;Ljava/lang/String;)Z", null, null);
            should.visitCode();
            should.visitInsn(Opcodes.ICONST_1);
            should.visitVarInsn(Opcodes.ISTORE, 3);
            if (vetoMixin != null) {
                Label skip = new Label();
                should.visitVarInsn(Opcodes.ALOAD, 2);
                should.visitLdcInsn(vetoMixin);
                should.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/String", "equals",
                        "(Ljava/lang/Object;)Z", false);
                should.visitJumpInsn(Opcodes.IFEQ, skip);
                should.visitInsn(Opcodes.ICONST_0);
                should.visitVarInsn(Opcodes.ISTORE, 3);
                should.visitLabel(skip);
            }
            if (vetoTarget != null) {
                Label skip = new Label();
                should.visitVarInsn(Opcodes.ALOAD, 1);
                should.visitLdcInsn(vetoTarget);
                should.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/String", "equals",
                        "(Ljava/lang/Object;)Z", false);
                should.visitJumpInsn(Opcodes.IFEQ, skip);
                should.visitInsn(Opcodes.ICONST_0);
                should.visitVarInsn(Opcodes.ISTORE, 3);
                should.visitLabel(skip);
            }
            should.visitVarInsn(Opcodes.ILOAD, 3);
            should.visitInsn(Opcodes.IRETURN);
            should.visitMaxs(0, 0);
            should.visitEnd();

            MethodVisitor refmap = writer.visitMethod(Opcodes.ACC_PUBLIC, "getRefMapperConfig",
                    "()Ljava/lang/String;", null, null);
            refmap.visitCode();
            refmap.visitInsn(Opcodes.ACONST_NULL);
            refmap.visitInsn(Opcodes.ARETURN);
            refmap.visitMaxs(0, 0);
            refmap.visitEnd();

            MethodVisitor accept = writer.visitMethod(Opcodes.ACC_PUBLIC, "acceptTargets",
                    "(Ljava/util/Set;Ljava/util/Set;)V", null, null);
            accept.visitCode();
            accept.visitInsn(Opcodes.RETURN);
            accept.visitMaxs(0, 0);
            accept.visitEnd();

            MethodVisitor mixins = writer.visitMethod(Opcodes.ACC_PUBLIC, "getMixins", "()Ljava/util/List;", null, null);
            mixins.visitCode();
            mixins.visitInsn(Opcodes.ACONST_NULL);
            mixins.visitInsn(Opcodes.ARETURN);
            mixins.visitMaxs(0, 0);
            mixins.visitEnd();

            for (String hook : new String[] {"preApply", "postApply"}) {
                MethodVisitor apply = writer.visitMethod(Opcodes.ACC_PUBLIC, hook,
                        "(Ljava/lang/String;Lorg/objectweb/asm/tree/ClassNode;Ljava/lang/String;"
                                + "Lorg/spongepowered/asm/mixin/extensibility/IMixinInfo;)V",
                        null, null);
                apply.visitCode();
                apply.visitInsn(Opcodes.RETURN);
                apply.visitMaxs(0, 0);
                apply.visitEnd();
            }
            writer.visitEnd();
            return writer.toByteArray();
        }
    }

    // ------------------------------------------------------------------ 注册表夹具

    private static InjectionTargetRegistry resolvedRegistry() {
        return absentRegistry("-");
    }

    /** 指定类按「类解析不到」回答的注册表：其余目标一律可解析。 */
    private static InjectionTargetRegistry absentRegistry(String absentClass) {
        return new InjectionTargetRegistry() {
            @Override
            public UmIr.Side hostSide() {
                return UmIr.Side.BOTH;
            }

            @Override
            public Resolution resolve(String targetClass, String member) {
                if (targetClass.equals(absentClass)) {
                    return new Resolution.Unresolved(Refusals.capabilityGap(
                            "mixin-preflight",
                            "夹具注册表：按指定码回答目标不可解析",
                            "CLS-005",
                            CapabilityGapCodes.Code.MIXIN_TARGET_CLASS_UNRESOLVED.code(),
                            targetClass + "#" + member,
                            "夹具注册表回答 " + targetClass + " 不在宿主里"));
                }
                return new Resolution.Resolved(targetClass, member, "夹具注册表：目标可解析");
            }
        };
    }
}
