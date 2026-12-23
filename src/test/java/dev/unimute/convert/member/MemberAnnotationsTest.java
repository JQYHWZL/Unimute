package dev.unimute.convert.member;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.convert.FabricConverter;
import dev.unimute.convert.GapLedger;
import dev.unimute.failure.CapabilityGap;
import dev.unimute.failure.CapabilityGapCodes;
import dev.unimute.failure.LoadReport;
import dev.unimute.convert.MixinClassReader;
import dev.unimute.testsupport.ModJarBuilder;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 成员级注解的记载与留痕边界：六个注解读成四要素记载（注解 / 成员 / 描述符 / 溯源），
 * 但记载<b>不放行</b>——UMIR v1 没有成员声明槽位，{@code @Shadow}/{@code @Final}/{@code @Mutable}
 * 的语义无处落地，按 {@code docs/neo-forge-capabilities.md} 的 G2 与 CLS-006 继续拒绝，
 * 拒绝理由里必须能读出成员名、描述符与制品位置。
 *
 * <p>包外注解（{@code @Deprecated} 这类）不是模组对宿主的声明，只留痕不拒绝。
 */
class MemberAnnotationsTest {

    private static final String MIXIN = "Lorg/spongepowered/asm/mixin/Mixin;";
    private static final String SHADOW = "Lorg/spongepowered/asm/mixin/Shadow;";
    private static final String UNIQUE = "Lorg/spongepowered/asm/mixin/Unique;";
    private static final String FINAL = "Lorg/spongepowered/asm/mixin/Final;";
    private static final String MUTABLE = "Lorg/spongepowered/asm/mixin/Mutable;";
    private static final String ACCESSOR = "Lorg/spongepowered/asm/mixin/gen/Accessor;";
    private static final String INVOKER = "Lorg/spongepowered/asm/mixin/gen/Invoker;";
    private static final String INJECT = "Lorg/spongepowered/asm/mixin/injection/Inject;";
    /**
     * 一个仍在 Mixin 家族、且**不在 ExtrasKind 注册表**里、我们确实没承载的注解：用来验证「未承载的成员注解
     * 记缺口、不整件拒」。@WrapOperation 曾是这里的样本，但它已被注入侧 ExtrasStage 承载（ExtrasKind 注册表），
     * 转换层不再为它记缺口（UNIM-366），所以样本换成 @Intrinsic。
     */
    private static final String INTRINSIC = "Lorg/spongepowered/asm/mixin/Intrinsic;";

    private static final String MIXIN_CLASS = "com.example.mixin.MemberMixin";
    private static final String MIXIN_ENTRY = "com/example/mixin/MemberMixin.class";

    @Test
    void recordsTheSixMemberAnnotationsWithMemberDescriptorAndOrigin() {
        MemberAnnotations.Enrichment enrichment =
                MemberAnnotations.enrich("FABRIC", MIXIN_CLASS, MIXIN_ENTRY, memberAnnotationMixin());

        Set<String> kinds = new TreeSet<>();
        for (MemberAnnotations.MemberAnnotation member : enrichment.members()) {
            kinds.add(member.kind().annotationName());
        }
        assertEquals(
                Set.of("Shadow", "Unique", "Final", "Mutable", "Accessor", "Invoker"), kinds, "六个成员级注解必须全部被识别");

        MemberAnnotations.MemberAnnotation finalOnCount = enrichment.members().stream()
                .filter(member -> member.kind() == MemberAnnotations.Kind.FINAL)
                .findFirst()
                .orElseThrow(() -> new AssertionError("缺少 @Final 记载: " + enrichment.members()));
        assertEquals("count", finalOnCount.member());
        assertEquals("I", finalOnCount.descriptor());
        assertEquals(MIXIN_ENTRY, finalOnCount.origin().path());
        assertEquals(MIXIN_CLASS + "#count@Final", finalOnCount.origin().pointer());
        assertTrue(!finalOnCount.onMethod(), "字段描述符不该被判成方法");

        MemberAnnotations.MemberAnnotation shadowMethod = enrichment.members().stream()
                .filter(member -> member.kind() == MemberAnnotations.Kind.SHADOW && member.onMethod())
                .findFirst()
                .orElseThrow(() -> new AssertionError("方法级 @Shadow 必须被单独记载: " + enrichment.members()));
        assertEquals("tickHook()V", shadowMethod.member() + shadowMethod.descriptor());

        Map<String, MixinClassReader.Unmapped> residual = new LinkedHashMap<>();
        for (MixinClassReader.Unmapped item : enrichment.declared().unmappable()) {
            residual.put(item.declaration(), item);
        }
        // 六种成员注解现在都有载体：@Shadow/@Final/@Mutable 在 shadowMembers/finalMembers，
        // @Unique 在 uniqueMembers。未映射清单必须是空的——再记一条就是同一件事记两遍，
        // 而清单非空即 CLS-006，重复记账会把正常制品判死。
        assertEquals(
                Set.of(),
                residual.keySet(),
                () -> "已承载的成员注解不许再进未映射清单（含成员级 @Unique）: " + residual.keySet());
        assertEquals(
                List.of("flag:Z"),
                enrichment.uniqueMembers(),
                () -> "成员级 @Unique 的事实必须单列在 uniqueMembers 里: " + enrichment.uniqueMembers());
        assertTrue(
                enrichment.shadowMembers().containsAll(List.of("cache:Ljava/util/Map;", "count:I")),
                () -> "已承载的影子成员必须出现在消费方读的那一栏里: " + enrichment.shadowMembers());
        assertEquals(
                List.of("count:I"),
                enrichment.finalMembers(),
                () -> "@Final 的事实必须单列在 finalMembers 里: " + enrichment.finalMembers());
    }

    @Test
    void descriptorlessSelectorIsCarriedInsteadOfRecordedInTheConverter() {
        MemberAnnotations.Enrichment enrichment = MemberAnnotations.enrich(
                "FABRIC", MIXIN_CLASS, MIXIN_ENTRY, mixinWithDescriptorlessSelector());

        // 裸名选择器（`method = "tick"`）是上游合规写法：转换层把它原样下发成一条注入，落点唯一性由
        // 预检层的宿主索引判（承接用例 dev.unimute.preflight.host.JarInjectionTargetBareNameTest，
        // 码 MIXIN_TARGET_MEMBER_AMBIGUOUS，我方债、继续加载并逐条点名）。转换层再记一条未承载声明就是
        // 同一件事记两遍，而清单非空即 CLS-006——重复记账会把正常制品判死。
        assertTrue(
                enrichment.declared().unmappable().stream()
                        .noneMatch(item -> item.declaration().equals("injection-selector-without-descriptor")),
                () -> "转换层不许为裸名选择器记未承载声明，那一栏由预检层承接: "
                        + enrichment.declared().unmappable());
        assertEquals(
                List.of("tick"),
                enrichment.declared().injections().stream().map(MixinClassReader.Injection::targetMember).toList(),
                () -> "裸名选择器必须原样下发成注入，不许被猜成别的落点、也不许被丢掉: "
                        + enrichment.declared().injections());
    }

    @Test
    void foreignMemberAnnotationIsTracedButNeverRefused(@TempDir Path directory) throws IOException {
        byte[] bytes = mixinWithForeignMemberAnnotation();
        MemberAnnotations.Enrichment enrichment = MemberAnnotations.enrich("FABRIC", MIXIN_CLASS, MIXIN_ENTRY, bytes);

        assertTrue(
                enrichment.declared().unmappable().isEmpty(),
                () -> "包外成员注解不是模组对宿主的声明，不该产生未映射声明: "
                        + enrichment.declared().unmappable());
        assertEquals(
                List.of("Deprecated"),
                enrichment.declared().ignoredAnnotations().stream()
                        .map(MixinClassReader.IgnoredAnnotation::annotation)
                        .toList(),
                () -> "被忽略的成员注解必须留痕，重建时不许蒸发: " + enrichment.declared().ignoredAnnotations());

        FabricConverter.Outcome outcome = new FabricConverter().convert(modJar(directory, bytes));
        assertInstanceOf(
                FabricConverter.Outcome.Converted.class, outcome, () -> "@Deprecated 不许再造成整件拒绝: " + outcome);
    }

    @Test
    void unimplementedMixinMemberAnnotationBecomesAGapInsteadOfRefusingTheArtifact(@TempDir Path directory) throws IOException {
        byte[] bytes = mixinWithUnimplementedMixinMemberAnnotation();
        MemberAnnotations.Enrichment enrichment = MemberAnnotations.enrich("FABRIC", MIXIN_CLASS, MIXIN_ENTRY, bytes);

        List<MixinClassReader.Unmapped> wrapOperations = enrichment.declared().unmappable().stream()
                .filter(item -> item.declaration().equals("Intrinsic"))
                .toList();
        assertEquals(1, wrapOperations.size(), () -> "Mixin 家族里 v1 没实现的成员注解必须仍记成未承载: " + wrapOperations);

        // 未实现的 Mixin 家族成员注解是**我方债**（码已登记：MIXIN_INJECTOR_UNSUPPORTED），按缺口台账继续加载，
        // 判决 REFUSED（我方债）、不进通过率分子；整件拒绝会把「我们没实现」写成制品的缺陷。
        FabricConverter.Outcome.Converted converted = assertInstanceOf(
                FabricConverter.Outcome.Converted.class,
                new FabricConverter().convert(modJar(directory, bytes)),
                () -> "未实现的 Mixin 家族成员注解不许把整件判死");
        assertTrue(
                converted.ir().unmappedDeclarations().isEmpty(),
                () -> "缺口不进 unmappedDeclarations，否则按 CLS-006 拒绝: " + converted.ir().unmappedDeclarations());
        CapabilityGap gap = converted.gaps().stream()
                .filter(item -> item.declaration().equals("Intrinsic"))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Intrinsic 必须进缺口台账: " + converted.gaps()));
        assertEquals("MIXIN_INJECTOR_UNSUPPORTED", gap.code(), "挂的必须是已登记的那一枚码");
        LoadReport.Detail line = GapLedger.reportDetails(converted.gaps()).stream()
                .filter(detail -> detail.subject().contains("Intrinsic"))
                .findFirst()
                .orElseThrow(() -> new AssertionError("启动摘要必须逐条列出这条缺口: " + converted.gaps()));
        assertEquals("MIXIN_INJECTOR_UNSUPPORTED", line.code());
        assertEquals(
                LoadReport.Verdict.PARTIALLY_EFFECTIVE,
                LoadReport.Artifact.deriveDelivered(List.of(line)),
                "进了运行期但带债：落地程度是 PARTIALLY_EFFECTIVE，通过率口径记 REFUSED（我方债）");
    }

    @Test
    void memberAnnotatedArtifactConvertsAndSpellsTheUncarriedMemberOut(@TempDir Path directory) throws IOException {
        FabricConverter.Outcome outcome = new FabricConverter().convert(modJar(directory, memberAnnotationMixin()));

        // 名字与判据必须一致：已承载的成员注解不再导致拒绝，没有载体的 @Unique 走缺口放行。
        FabricConverter.Outcome.Converted converted = assertInstanceOf(
                FabricConverter.Outcome.Converted.class,
                outcome,
                () -> "成员注解不许再把整件判死：已承载的进 IR，没载体的进缺口台账: " + outcome);
        assertTrue(
                converted.ir().unmappedDeclarations().isEmpty(),
                () -> "缺口不进 unmappedDeclarations，否则按 CLS-006 拒绝: " + converted.ir().unmappedDeclarations());
        List<CapabilityGap> uniqueGaps = converted.gaps().stream()
                .filter(gap -> gap.declaration().equals("mixinMember.unique"))
                .toList();
        assertEquals(
                0,
                uniqueGaps.size(),
                () -> "成员级 @Unique 已有载体，不许再进缺口台账（UNIQUE_MEMBER_UNSUPPORTED 计数必须是 0）: "
                        + converted.gaps());
        assertEquals(
                List.of("flag:Z"),
                converted.ir().mixins().get(0).mixins().get(0).uniqueMembers(),
                "IR 里必须带着这条成员，否则消费方还得回头直读 jar");
    }

    // ------------------------------------------------------------------ 夹具

    private static Path modJar(Path directory, byte[] mixinBytes) throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put(
                "fabric.mod.json",
                """
                {
                  "schemaVersion": 1,
                  "id": "membermod",
                  "version": "1.0.0",
                  "mixins": ["membermod.mixins.json"]
                }
                """.getBytes(StandardCharsets.UTF_8));
        entries.put(
                "membermod.mixins.json",
                """
                {
                  "package": "com.example.mixin",
                  "mixins": ["MemberMixin"]
                }
                """.getBytes(StandardCharsets.UTF_8));
        entries.put(MIXIN_ENTRY, mixinBytes);
        return ModJarBuilder.write(directory.resolve("mods"), "membermod-1.0.0.jar", entries);
    }

    /** 六个成员级注解各来一份，外加一条显式描述符的 @Inject（对照组）。 */
    private static byte[] memberAnnotationMixin() {
        ClassWriter writer = newWriter();
        declareMixinTarget(writer);

        field(writer, "name", "Ljava/lang/String;", SHADOW);
        field(writer, "count", "I", SHADOW, FINAL);
        field(writer, "flag", "Z", UNIQUE);
        field(writer, "cache", "Ljava/util/Map;", SHADOW, MUTABLE);
        methodWithValue(writer, "getName", "()Ljava/lang/String;", ACCESSOR, "name");
        methodWithValue(writer, "callTick", "()V", INVOKER, "tick");
        method(writer, "tickHook", "()V", SHADOW);
        methodWithElement(writer, "onUpdate", "()V", INJECT, "method", "tick()V");

        writer.visitEnd();
        return writer.toByteArray();
    }

    private static byte[] mixinWithDescriptorlessSelector() {
        ClassWriter writer = newWriter();
        declareMixinTarget(writer);
        field(writer, "flag", "Z", UNIQUE);
        methodWithElement(writer, "onUpdate", "()V", INJECT, "method", "tick");
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** 包外的成员注解：{@code @Deprecated} 只描述既有事实，不改变注入目标。 */
    private static byte[] mixinWithForeignMemberAnnotation() {
        ClassWriter writer = newWriter();
        declareMixinTarget(writer);
        field(writer, "legacy", "I", "Ljava/lang/Deprecated;");
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** Mixin 家族里 v1 没实现的成员注解：语义不明就必须拒绝，不许放行后运行期再看。 */
    private static byte[] mixinWithUnimplementedMixinMemberAnnotation() {
        ClassWriter writer = newWriter();
        declareMixinTarget(writer);
        field(writer, "flag", "Z", UNIQUE);
        method(writer, "wrapTick", "()V", INTRINSIC);
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static void declareMixinTarget(ClassWriter writer) {
        AnnotationVisitor mixin = writer.visitAnnotation(MIXIN, true);
        AnnotationVisitor targets = mixin.visitArray("targets");
        targets.visit(null, "net.minecraft.client.MinecraftClient");
        targets.visitEnd();
        mixin.visitEnd();
    }

    private static ClassWriter newWriter() {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC, MIXIN_CLASS.replace('.', '/'), null, "java/lang/Object", null);
        return writer;
    }

    private static void field(ClassWriter writer, String name, String descriptor, String... annotations) {
        FieldVisitor field = writer.visitField(Opcodes.ACC_PRIVATE, name, descriptor, null, null);
        for (String annotation : annotations) {
            field.visitAnnotation(annotation, true).visitEnd();
        }
        field.visitEnd();
    }

    private static void method(ClassWriter writer, String name, String descriptor, String annotation) {
        MethodVisitor visitor = writer.visitMethod(Opcodes.ACC_PUBLIC, name, descriptor, null, null);
        visitor.visitAnnotation(annotation, true).visitEnd();
        visitor.visitCode();
        visitor.visitInsn(Opcodes.RETURN);
        visitor.visitMaxs(0, 0);
        visitor.visitEnd();
    }

    private static void methodWithValue(
            ClassWriter writer, String name, String descriptor, String annotation, String value) {
        methodWithElement(writer, name, descriptor, annotation, "value", value);
    }

    private static void methodWithElement(
            ClassWriter writer,
            String name,
            String descriptor,
            String annotation,
            String element,
            String value) {
        MethodVisitor visitor = writer.visitMethod(Opcodes.ACC_PUBLIC, name, descriptor, null, null);
        AnnotationVisitor annotationVisitor = visitor.visitAnnotation(annotation, true);
        annotationVisitor.visit(element, value);
        annotationVisitor.visitEnd();
        visitor.visitCode();
        visitor.visitInsn(Opcodes.RETURN);
        visitor.visitMaxs(0, 0);
        visitor.visitEnd();
    }
}
