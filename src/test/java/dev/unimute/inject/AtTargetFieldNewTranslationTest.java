package dev.unimute.inject;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.inject.injectAt.AtTarget;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/**
 * {@code @At(FIELD)} / {@code @At(NEW)} / 旧写法 {@code owner.name(desc)} 的落点也必须换到宿主命名空间。
 *
 * <p>真机形态（fabric-api-0.92.12 的 fabric-lifecycle-events / fabric-data-generation）：
 *
 * <ul>
 *   <li>{@code @At(value="FIELD", target="Lnet/minecraft/server/world/ServerWorld;inBlockTick:Z")}：
 *       AtTarget 只认方法形态，字段字面量被整条跳过，留在 Yarn/mojmap 拼写里一处都匹配不上，
 *       最后被折成 {@code MIXIN_REQUIRE_COUNT_UNMET site=0/1}；</li>
 *   <li>{@code @At(value="NEW", target="net/minecraft/world/chunk/WorldChunk")}：NEW 的落点是类名，
 *       同样不经过类名翻译；</li>
 *   <li>{@code @At(value="INVOKE_ASSIGN", target="com/google/common/collect/Maps.newHashMap()...")}：
 *       Mixin 旧写法，AtTarget 解析返回空，落点原样留在带点的形态里；</li>
 *   <li>同名成员在 refmap 里有两条（{@code BlockStateModelGenerator#register} 与
 *       {@code ItemModelGenerator#register}）：不带 owner 的整条查询只会得到歧义，必须先用原文 owner 查。</li>
 * </ul>
 *
 * <p>每条用例的变量只有「翻译器给不给 / 落点形态是什么」：给 → 落点按宿主名找到那条指令；
 * 不给 → 仍按原文留下。这样判据两侧都被执行过。
 */
class AtTargetFieldNewTranslationTest {

    private static final String MIXIN = "bench/AtFieldMixin";
    private static final String HOST = "bench/AtFieldHost";

    @Test
    void aFieldLiteralIsRewrittenWithItsColonDescriptor() {
        InjectionPoint field = new InjectionPoint(AtKind.FIELD,
                Optional.of("Lnet/minecraft/server/world/ServerWorld;inBlockTick:Z"),
                OptionalInt.empty(), Optional.empty(), OptionalInt.empty(), OptionalInt.empty(), Optional.empty());
        ParseContext context = context(new TargetNameTranslation() {
            @Override
            public Outcome translate(String requestedInternalName) {
                return new Outcome.Translated(requestedInternalName);
            }

            @Override
            public Optional<AtTarget> translateAtTarget(String mixinClassInternal, String translatedClassInternal,
                    String name, String descriptor) {
                // 整条查询必须带原文 owner：refmap 的键是 `Lowner;name:desc`，只给名字会在同名条目上歧义。
                if (!"Lnet/minecraft/server/world/ServerWorld;inBlockTick".equals(name)
                        || !":Z".equals(descriptor)) {
                    return Optional.empty();
                }
                return AtTarget.parse("Lnet/minecraft/class_3218;field_13953:Z");
            }
        });

        InjectionPoint translated = context.hostAtTarget(field, "net/minecraft/class_3218");

        assertEquals(Optional.of("Lnet/minecraft/class_3218;field_13953:Z"), translated.target(),
                "字段落点的 owner/name 要按整条换到宿主命名空间，冒号与字段描述符保留原样");
    }

    @Test
    void aFieldLiteralFallsBackToNameOnlyTranslation() {
        InjectionPoint field = new InjectionPoint(AtKind.FIELD,
                Optional.of("Lbench/Old;oldField:I"),
                OptionalInt.empty(), Optional.empty(), OptionalInt.empty(), OptionalInt.empty(), Optional.empty());
        ParseContext context = context(new TargetNameTranslation() {
            @Override
            public Outcome translate(String requestedInternalName) {
                return requestedInternalName.equals("bench/Old")
                        ? new Outcome.Translated("bench/New")
                        : new Outcome.Translated(requestedInternalName);
            }

            @Override
            public Optional<String> translateMemberName(String mixinClassInternal, String translatedClassInternal,
                    String name, String descriptor) {
                return name.equals("oldField") ? Optional.of("newField") : Optional.empty();
            }
        });

        assertEquals(Optional.of("Lbench/New;newField:I"),
                context.hostAtTarget(field, "bench/New").target(),
                "没有整条翻译时字段落点按 owner + name 翻，描述符以 `:desc` 形态保留");
    }

    @Test
    void aNewTargetTranslatesItsClassName() {
        InjectionPoint point = new InjectionPoint(AtKind.NEW,
                Optional.of("net/minecraft/world/chunk/WorldChunk"),
                OptionalInt.empty(), Optional.empty(), OptionalInt.empty(), OptionalInt.empty(), Optional.empty());
        ParseContext context = context(new TargetNameTranslation() {
            @Override
            public Outcome translate(String requestedInternalName) {
                return requestedInternalName.equals("net/minecraft/world/chunk/WorldChunk")
                        ? new Outcome.Translated("net/minecraft/class_2818")
                        : new Outcome.Translated(requestedInternalName);
            }
        });

        assertEquals(Optional.of("Lnet/minecraft/class_2818;"),
                context.hostAtTarget(point, "net/minecraft/class_2818").target(),
                "NEW 的落点按类名那一维翻译；已翻出来的名字按字节码键形态写成 L…;");
    }

    @Test
    void theLegacyOwnerDotNameLiteralIsParsedAndCanonicalised() {
        AtTarget parsed = AtTarget.parse("com/google/common/collect/Maps.newHashMap()Ljava/util/HashMap;")
                .orElseThrow(() -> new AssertionError("Mixin 旧写法 owner.name(desc) 必须被认出来"));
        assertEquals("com/google/common/collect/Maps", parsed.owner());
        assertEquals("newHashMap", parsed.name());
        assertEquals("()Ljava/util/HashMap;", parsed.descriptor());

        InjectionPoint legacy = new InjectionPoint(AtKind.INVOKE_ASSIGN,
                Optional.of("com/google/common/collect/Maps.newHashMap()Ljava/util/HashMap;"),
                OptionalInt.of(0), Optional.empty(), OptionalInt.empty(), OptionalInt.empty(), Optional.empty());
        InjectionPoint host = context(TargetNameTranslation.IDENTITY).hostAtTarget(legacy, "net/minecraft/class_4916");
        assertEquals(Optional.of("Lcom/google/common/collect/Maps;newHashMap()Ljava/util/HashMap;"),
                host.target(),
                "旧写法要规范成引擎匹配用的 Lowner;name(desc) 形态；不认它这条注入点永远 0 命中");
    }

    @Test
    void aTranslatedFieldTargetLandsInTheEngine() {
        InjectionEngine.Outcome outcome = applyField(new TargetNameTranslation() {
            @Override
            public Outcome translate(String requestedInternalName) {
                return requestedInternalName.equals("bench/Old")
                        ? new Outcome.Translated("bench/New")
                        : new Outcome.Translated(requestedInternalName);
            }

            @Override
            public Optional<String> translateMemberName(String mixinClassInternal, String translatedClassInternal,
                    String name, String descriptor) {
                return name.equals("oldField") ? Optional.of("newField") : Optional.empty();
            }
        }, "Lbench/Old;oldField:I");

        assertTrue(outcome.of(InjectionEngine.Status.APPLIED).stream()
                        .anyMatch(entry -> entry.targetClass().equals(HOST.replace('/', '.'))),
                "翻译之后的 FIELD 落点应命中宿主里的 GETSTATIC，台账 " + describe(outcome));
    }

    @Test
    void anUntranslatedFieldTargetStillMisses() {
        InjectionEngine.Outcome outcome = applyField(TargetNameTranslation.IDENTITY, "Lbench/Old;oldField:I");
        assertTrue(outcome.of(InjectionEngine.Status.APPLIED).isEmpty(),
                "唯一变量是翻译器不给：字段落点留在 bench/Old.oldField 上，一处都匹配不到");
        assertTrue(describe(outcome).contains("AT_TARGET_ABSENT_IN_METHOD"),
                "落空要带「注入点在这个方法里不存在」那一档，实际 " + describe(outcome));
    }

    @Test
    void aTranslatedNewTargetLandsInTheEngine() {
        InjectionEngine.Outcome outcome = applyNew(new TargetNameTranslation() {
            @Override
            public Outcome translate(String requestedInternalName) {
                return requestedInternalName.equals("bench/Old")
                        ? new Outcome.Translated("bench/New")
                        : new Outcome.Translated(requestedInternalName);
            }
        }, "bench/Old");

        assertTrue(outcome.of(InjectionEngine.Status.APPLIED).stream()
                        .anyMatch(entry -> entry.targetClass().equals(HOST.replace('/', '.'))),
                "翻译之后的 NEW 落点应命中宿主里的 new bench/New，台账 " + describe(outcome));
    }

    @Test
    void theLegacyInvokeLiteralLandsInTheEngine() {
        InjectionEngine.Outcome outcome = InjectionEngine.apply(
                List.of(new InjectionEngine.MixinSource(MIXIN.replace('/', '.'), legacyMixin(), 0)),
                new InjectionEngine.Targets(Map.of(HOST, legacyHost()), Map.of(), null)
                        .withTranslation(TargetNameTranslation.IDENTITY)
                        .withTypeAssignability(TypeAssignability.NONE));

        assertTrue(outcome.of(InjectionEngine.Status.APPLIED).stream()
                        .anyMatch(entry -> entry.targetClass().equals(HOST.replace('/', '.'))),
                "旧写法 owner.name(desc) 规范化后应命中共有的调用，台账 " + describe(outcome));
    }

    private static ParseContext context(TargetNameTranslation translation) {
        return new ParseContext(
                MIXIN.replace('/', '.'),
                "onField",
                "(Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;)V",
                List.of("bench/New"),
                TargetMethodInventory.of(Map.of("bench/New", Set.of("tick()V"))),
                translation);
    }

    private static String describe(InjectionEngine.Outcome outcome) {
        StringBuilder text = new StringBuilder();
        outcome.ledger().forEach(entry -> text.append(entry.status()).append(':').append(entry.code()).append(' '));
        return text.toString();
    }

    private static InjectionEngine.Outcome applyField(TargetNameTranslation translation, String atLiteral) {
        return InjectionEngine.apply(
                List.of(new InjectionEngine.MixinSource(MIXIN.replace('/', '.'), fieldMixin(atLiteral), 0)),
                new InjectionEngine.Targets(Map.of(HOST, fieldHost()), Map.of(), null)
                        .withTranslation(translation)
                        .withTypeAssignability(TypeAssignability.NONE));
    }

    private static InjectionEngine.Outcome applyNew(TargetNameTranslation translation, String atLiteral) {
        return InjectionEngine.apply(
                List.of(new InjectionEngine.MixinSource(MIXIN.replace('/', '.'), newMixin(atLiteral), 0)),
                new InjectionEngine.Targets(Map.of(HOST, newHost()), Map.of(), null)
                        .withTranslation(translation)
                        .withTypeAssignability(TypeAssignability.NONE));
    }

    private static byte[] fieldHost() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, HOST, null, "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "newField", "I", null, null).visitEnd();
        MethodVisitor tick = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "tick", "()V", null, null);
        tick.visitCode();
        tick.visitFieldInsn(Opcodes.GETSTATIC, "bench/New", "newField", "I");
        tick.visitInsn(Opcodes.POP);
        tick.visitInsn(Opcodes.RETURN);
        tick.visitMaxs(0, 0);
        tick.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static byte[] newHost() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, HOST, null, "java/lang/Object", null);
        MethodVisitor tick = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "tick", "()V", null, null);
        tick.visitCode();
        tick.visitTypeInsn(Opcodes.NEW, "bench/New");
        tick.visitInsn(Opcodes.DUP);
        tick.visitMethodInsn(Opcodes.INVOKESPECIAL, "bench/New", "<init>", "()V", false);
        tick.visitInsn(Opcodes.POP);
        tick.visitInsn(Opcodes.RETURN);
        tick.visitMaxs(0, 0);
        tick.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static byte[] legacyHost() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, HOST, null, "java/lang/Object", null);
        MethodVisitor tick = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "tick", "()V", null, null);
        tick.visitCode();
        tick.visitMethodInsn(Opcodes.INVOKESTATIC, "bench/pk/Legacy", "foo", "()V", false);
        tick.visitInsn(Opcodes.RETURN);
        tick.visitMaxs(0, 0);
        tick.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static byte[] fieldMixin(String atLiteral) {
        return mixin("FIELD", atLiteral);
    }

    private static byte[] newMixin(String atLiteral) {
        return mixin("NEW", atLiteral);
    }

    private static byte[] legacyMixin() {
        return mixin("INVOKE", "bench/pk/Legacy.foo()V");
    }

    /** 宿主目标类上的静态空处理器；Mixin 声明目标为 {@code HOST#tick()V}。 */
    private static byte[] mixin(String atKind, String atLiteral) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, MIXIN, null, "java/lang/Object", null);
        AnnotationVisitor mixinAnnotation = writer.visitAnnotation("Lorg/spongepowered/asm/mixin/Mixin;", false);
        AnnotationVisitor value = mixinAnnotation.visitArray("value");
        value.visit(null, Type.getObjectType(HOST));
        value.visitEnd();
        mixinAnnotation.visitEnd();

        MethodVisitor handler = writer.visitMethod(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC, "onTick",
                "(Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;)V", null, null);
        handler.visitCode();
        handler.visitInsn(Opcodes.RETURN);
        handler.visitMaxs(0, 0);
        handler.visitEnd();
        writeInject(handler, atKind, atLiteral);

        MethodVisitor empty = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        empty.visitCode();
        empty.visitVarInsn(Opcodes.ALOAD, 0);
        empty.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        empty.visitInsn(Opcodes.RETURN);
        empty.visitMaxs(0, 0);
        empty.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static void writeInject(MethodVisitor method, String atKind, String atLiteral) {
        AnnotationVisitor inject = method.visitAnnotation("Lorg/spongepowered/asm/mixin/injection/Inject;", true);
        AnnotationVisitor methods = inject.visitArray("method");
        methods.visit(null, "tick()V");
        methods.visitEnd();
        AnnotationVisitor at = inject.visitArray("at");
        AnnotationVisitor point = at.visitAnnotation(null, "Lorg/spongepowered/asm/mixin/injection/At;");
        point.visit("value", atKind);
        point.visit("target", atLiteral);
        point.visitEnd();
        at.visitEnd();
        inject.visitEnd();
    }
}
