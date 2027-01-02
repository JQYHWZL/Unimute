package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.convert.RefMap;
import dev.unimute.inject.InjectionEngine;
import dev.unimute.inject.TargetNameTranslation;
import dev.unimute.inject.TypeAssignability;
import dev.unimute.preflight.host.MappingProfile;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/**
 * 真机 c2me 判死的根因：{@code @ModifyArg} 的 {@code @At(target)} 写的是制品自己的命名空间（yarn 名），
 * owner 翻不进宿主时整条 refmap 查询被短路，落点判 {@code ARG_POINT_UNMATCHED}；而配对的
 * {@code @Redirect Maps.newHashMap()} 已落地并<b>故意返回 null</b>（让 {@code modifyMap} 把 null 换成
 * fastutil Map，省一次 HashMap 分配），结果 {@code CompoundTag.field_11515} 永远是 null——原版引导期
 * {@code class_3580 → class_2522 → CompoundTag.put} 抛 NPE，整件 refused（REGISTRY_NOT_BOOTSTRAPPED）。
 *
 * <p>夹具照抄真机两段（c2me-opts-allocs 的 {@code MixinNbtCompound}）：反射读 javap 得到的原注解与
 * 原 refmap 两条；宿主 {@code net/minecraft/class_2487} 的 {@code <init>()V} 就是
 * {@code this(Maps.newHashMap())}。断言落在两条：台账里 {@code @ModifyArg} 必须是 APPLIED；把改写后的两个
 * 类真的加载起来执行 {@code new class_2487()}，{@code field_11515} 必须非 null。
 */
class ModifyArgYarnAtTargetRefMapTest {

    private static final String MIXIN_INTERNAL = "com/ishland/c2me/opts/allocs/mixin/MixinNbtCompound";
    private static final String MIXIN_DOTTED = "com.ishland.c2me.opts.allocs.mixin.MixinNbtCompound";
    private static final String COMPOUND = "net/minecraft/class_2487";

    /** 原样抄自 c2me-opts-allocs-mc1.20.1-refmap.json 的 MixinNbtCompound 两条。 */
    private static final String REFMAP_JSON = """
            { "mappings": { "com/ishland/c2me/opts/allocs/mixin/MixinNbtCompound": {
              "<init>()V": "Lnet/minecraft/class_2487;<init>()V",
              "Lnet/minecraft/nbt/NbtCompound;<init>(Ljava/util/Map;)V":
                  "Lnet/minecraft/class_2487;<init>(Ljava/util/Map;)V"
            } } }
            """;

    @Test
    void thePairedModifyArgLandsWhenTheAtTargetOwnerIsAYarnName() throws Exception {
        byte[] host = compoundTag();
        RefMap refMap = RefMap.parse(REFMAP_JSON.getBytes(StandardCharsets.UTF_8), Optional.empty(),
                MappingProfile.minecraft1201());
        TargetNameTranslation translation = HostNamespaceTranslation.forHost(
                Map.of(COMPOUND, host), Map.of(MIXIN_INTERNAL, refMap));
        byte[] mixin = mixinBytes();

        InjectionEngine.Outcome outcome = InjectionEngine.apply(
                List.of(new InjectionEngine.MixinSource(MIXIN_DOTTED, mixin, 0)),
                new InjectionEngine.Targets(Map.of(COMPOUND, host), Map.of())
                        .withTranslation(translation)
                        .withTypeAssignability(TypeAssignability.NONE));

        String ledger = outcome.ledger().toString();
        assertTrue(outcome.ledger().stream().noneMatch(entry ->
                        entry.code().equals("ARG_POINT_UNMATCHED")),
                "yarn owner 的 @At(target) 必须经 refmap 整条翻到 class_2487，不许再判 ARG_POINT_UNMATCHED：" + ledger);
        List<InjectionEngine.LedgerEntry> applied = outcome.of(InjectionEngine.Status.APPLIED).stream()
                .filter(entry -> entry.mixinClass().equals(MIXIN_DOTTED))
                .toList();
        assertEquals(2, applied.size(), "Redirect 与配对的 ModifyArg 都该落地：" + ledger);
        assertTrue(applied.stream().anyMatch(entry -> entry.annotation().contains("ModifyArg")),
                "ModifyArg 这条必须是 APPLIED；缺了它 Redirect 返回的 null 就留在了 field_11515：" + ledger);

        byte[] transformed = outcome.transformedClasses().get(COMPOUND);
        assertNotNull(transformed, "宿主要交回改写后的字节：" + ledger);
        int[] handlerCalls = countCalls(transformed, "<init>", "()V", MIXIN_INTERNAL, "modifyMap");
        assertEquals(1, handlerCalls[0], "<init>()V 里要把实参交给 modifyMap 改写，否则 field_11515 仍是 null：" + ledger);

        // 真的跑一遍：new class_2487() 之后 field_11515 必须被 modifyMap 换成了非 null 的 Map。
        // 运行期加载的 Mixin 类字节也要用本轮交付的那一份（private static 处理器已放宽为 public），
        // 不能拿 jar 原字节——上游 Mixin 会把处理器合进宿主，我们是把宿主调用指向 Mixin 类，
        // 原字节的 private 会在调用点 IllegalAccessError。
        byte[] deliveredMixin = outcome.transformedClasses().get(MIXIN_INTERNAL);
        assertNotNull(deliveredMixin,
                "放宽后的 Mixin 类字节必须出现在交付产物里：" + outcome.transformedClasses().keySet());
        Class<?> compound = isolated(Map.of(COMPOUND.replace('/', '.'), transformed,
                MIXIN_INTERNAL.replace('/', '.'), deliveredMixin)).loadClass(COMPOUND.replace('/', '.'));
        Object instance = compound.getDeclaredConstructor().newInstance();
        Field tags = compound.getDeclaredField("field_11515");
        tags.setAccessible(true);
        assertNotNull(tags.get(instance),
                "CompoundTag.<init>()V → redirect 返回 null → modifyMap 换成 Map：field_11515 不得为 null");
    }

    @Test
    void withoutTheRefMapEntryTheModifyArgStillMissesInsteadOfGuessing() throws Exception {
        byte[] host = compoundTag();
        TargetNameTranslation translation = HostNamespaceTranslation.forHost(Map.of(COMPOUND, host), Map.of());
        InjectionEngine.Outcome outcome = InjectionEngine.apply(
                List.of(new InjectionEngine.MixinSource(MIXIN_DOTTED, mixinBytes(), 0)),
                new InjectionEngine.Targets(Map.of(COMPOUND, host), Map.of())
                        .withTranslation(translation)
                        .withTypeAssignability(TypeAssignability.NONE));

        assertTrue(outcome.of(InjectionEngine.Status.APPLIED).stream()
                        .noneMatch(entry -> entry.annotation().contains("ModifyArg")),
                "没有 refmap、又没有别的命名空间依据：不猜名字，这条仍是缺席：" + outcome.ledger());
        assertFalse(outcome.of(InjectionEngine.Status.APPLIED).stream()
                        .anyMatch(entry -> entry.annotation().contains("ModifyArg") && entry.code().isEmpty()
                                && entry.site().isBlank()),
                "缺席不许被当成 APPLIED");
    }

    /** 宿主 {@code class_2487}：{@code <init>()V { this(Maps.newHashMap()); }} + {@code <init>(Map)} 写 field_11515。 */
    private static byte[] compoundTag() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, COMPOUND, null, "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_PRIVATE | Opcodes.ACC_FINAL, "field_11515", "Ljava/util/Map;", null, null)
                .visitEnd();

        MethodVisitor empty = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        empty.visitCode();
        empty.visitVarInsn(Opcodes.ALOAD, 0);
        empty.visitMethodInsn(Opcodes.INVOKESTATIC, "com/google/common/collect/Maps", "newHashMap",
                "()Ljava/util/HashMap;", false);
        empty.visitMethodInsn(Opcodes.INVOKESPECIAL, COMPOUND, "<init>", "(Ljava/util/Map;)V", false);
        empty.visitInsn(Opcodes.RETURN);
        empty.visitMaxs(0, 0);
        empty.visitEnd();

        MethodVisitor map = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "(Ljava/util/Map;)V", null, null);
        map.visitCode();
        map.visitVarInsn(Opcodes.ALOAD, 0);
        map.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        map.visitVarInsn(Opcodes.ALOAD, 0);
        map.visitVarInsn(Opcodes.ALOAD, 1);
        map.visitFieldInsn(Opcodes.PUTFIELD, COMPOUND, "field_11515", "Ljava/util/Map;");
        map.visitInsn(Opcodes.RETURN);
        map.visitMaxs(0, 0);
        map.visitEnd();

        writer.visitEnd();
        return writer.toByteArray();
    }

    /** 照抄真机 {@code MixinNbtCompound}：{@code @Redirect Maps.newHashMap → null} + {@code @ModifyArg <init>(Map)}。 */
    private static byte[] mixinBytes() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, MIXIN_INTERNAL, null,
                "java/lang/Object", null);
        AnnotationVisitor mixin = writer.visitAnnotation("Lorg/spongepowered/asm/mixin/Mixin;", true);
        AnnotationVisitor value = mixin.visitArray("value");
        value.visit(null, Type.getObjectType(COMPOUND));
        value.visitEnd();
        mixin.visitEnd();

        MethodVisitor redirect = writer.visitMethod(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC,
                "redirectNewHashMap", "()Ljava/util/HashMap;", null, null);
        redirect.visitCode();
        redirect.visitInsn(Opcodes.ACONST_NULL);
        redirect.visitInsn(Opcodes.ARETURN);
        redirect.visitMaxs(0, 0);
        redirect.visitEnd();
        AnnotationVisitor redirectAnnotation = redirect.visitAnnotation(
                "Lorg/spongepowered/asm/mixin/injection/Redirect;", true);
        selectorArray(redirectAnnotation, "method", "<init>()V");
        at(redirectAnnotation, "INVOKE", "Lcom/google/common/collect/Maps;newHashMap()Ljava/util/HashMap;");
        redirectAnnotation.visitEnd();

        MethodVisitor modify = writer.visitMethod(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC,
                "modifyMap", "(Ljava/util/Map;)Ljava/util/Map;", null, null);
        modify.visitCode();
        modify.visitTypeInsn(Opcodes.NEW, "java/util/HashMap");
        modify.visitInsn(Opcodes.DUP);
        modify.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/util/HashMap", "<init>", "()V", false);
        modify.visitInsn(Opcodes.ARETURN);
        modify.visitMaxs(0, 0);
        modify.visitEnd();
        AnnotationVisitor modifyAnnotation = modify.visitAnnotation(
                "Lorg/spongepowered/asm/mixin/injection/ModifyArg;", true);
        selectorArray(modifyAnnotation, "method", "<init>()V");
        at(modifyAnnotation, "INVOKE", "Lnet/minecraft/nbt/NbtCompound;<init>(Ljava/util/Map;)V");
        modifyAnnotation.visit("index", 0);
        modifyAnnotation.visitEnd();

        MethodVisitor ctor = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        ctor.visitCode();
        ctor.visitVarInsn(Opcodes.ALOAD, 0);
        ctor.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        ctor.visitInsn(Opcodes.RETURN);
        ctor.visitMaxs(0, 0);
        ctor.visitEnd();

        writer.visitEnd();
        return writer.toByteArray();
    }

    private static void selectorArray(AnnotationVisitor annotation, String name, String selector) {
        AnnotationVisitor array = annotation.visitArray(name);
        array.visit(null, selector);
        array.visitEnd();
    }

    private static void at(AnnotationVisitor annotation, String kind, String target) {
        AnnotationVisitor point = annotation.visitAnnotation("at", "Lorg/spongepowered/asm/mixin/injection/At;");
        point.visit("value", kind);
        point.visit("target", target);
        point.visitEnd();
    }

    /** 目标方法 {@code name+descriptor} 里调用 {@code owner.name} 的条数（[0]=method insn 数）。 */
    private static int[] countCalls(byte[] classBytes, String methodName, String methodDescriptor,
            String owner, String callName) {
        int[] found = {0};
        new ClassReader(classBytes).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String descriptor, String signature,
                    String[] exceptions) {
                if (!name.equals(methodName) || !descriptor.equals(methodDescriptor)) {
                    return null;
                }
                return new MethodVisitor(Opcodes.ASM9) {
                    @Override
                    public void visitMethodInsn(int opcode, String callOwner, String callMethod,
                            String callDescriptor, boolean isInterface) {
                        if (callOwner.equals(owner) && callMethod.equals(callName)) {
                            found[0]++;
                        }
                    }
                };
            }
        }, 0);
        return found;
    }

    private static ClassLoader isolated(Map<String, byte[]> definitions) {
        return new ClassLoader(ModifyArgYarnAtTargetRefMapTest.class.getClassLoader()) {
            @Override
            protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                byte[] bytes = definitions.get(name);
                if (bytes == null) {
                    return super.loadClass(name, resolve);
                }
                synchronized (getClassLoadingLock(name)) {
                    Class<?> loaded = findLoadedClass(name);
                    if (loaded == null) {
                        loaded = defineClass(name, bytes, 0, bytes.length);
                    }
                    if (resolve) {
                        resolveClass(loaded);
                    }
                    return loaded;
                }
            }
        };
    }
}
