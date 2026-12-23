package dev.unimute.preflight;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.LoadRefusal;
import dev.unimute.ir.UmIr;
import dev.unimute.preflight.InjectionTargetRegistry.ClassCoverage;
import dev.unimute.preflight.InjectionTargetRegistry.IndexSource;
import dev.unimute.preflight.InjectionTargetRegistry.Resolution;
import dev.unimute.preflight.host.HostClassBoundary.Origin;
import dev.unimute.preflight.host.JarInjectionTargetRegistry;
import dev.unimute.testsupport.IrFixtures;
import dev.unimute.testsupport.ModJarBuilder;
import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 「目标类由**本批没装的模组**提供」与「我们证明不了它不存在」是两件事，结局也不同。
 *
 * <p>前者是**确定的缺席**：宿主没有、本批全部制品的类表里也没有（{@link Origin#ABSENT}）。上游对它的
 * 语义是不应用这条 mixin——模组带一份指向别的模组的 mixin 配置本来就正常（实测 modernfix 指向
 * {@code cofh.lib.util.flags.FlagManager}）。后者才是我们的盲区，按「不确定时默认拒绝」停在
 * `MIXIN_REQUIRED_TARGET_NOT_PROVEN_ABSENT`。
 *
 * <p>两条用例**唯一变量是 {@link InjectionTargetRegistry#targetOrigin(Object)} 的回答**：
 * `ABSENT` ⇒ 接受并留一行可见的缺席；`UNKNOWN` ⇒ 照旧拒绝。只做前一条会让「拒绝」变成永远不触发的死分支，
 * 只做后一条会让正常模组被整件拒掉。
 */
class MixinRequiredTargetAbsentOriginTest {

    private static final String PRESENT = "test.host.Present";
    private static final String ABSENT = "test.host.NoSuchClass";
    private static final String MOD_ID = "examplemod";
    private static final String TICK = "tick()V";

    @Test
    void anAbsentTargetClassIsAnAbsenceNotARefusal(@TempDir Path temp) throws IOException {
        MixinPreflight.Result result = preflight(temp, Origin.ABSENT);

        MixinPreflight.Result.Accepted accepted = assertInstanceOf(MixinPreflight.Result.Accepted.class, result,
                "目标类在宿主与本批制品里都不存在 = 确定的缺席，不许整件拒绝");
        List<MixinPreflight.OptionalMixinInapplicable> skipped = accepted.plan().optionalInapplicable();
        assertEquals(1, skipped.size(), "缺席必须留一行，不许静默少做");
        assertTrue(skipped.get(0).reason().contains(ABSENT),
                "那一行要点名缺席的目标类: " + skipped.get(0).reason());
    }

    @Test
    void anUnprovenTargetClassStillRefuses(@TempDir Path temp) throws IOException {
        MixinPreflight.Result result = preflight(temp, Origin.UNKNOWN);

        MixinPreflight.Result.Refused refused = assertInstanceOf(MixinPreflight.Result.Refused.class, result,
                "答不出「这个类在不在」= 我们的盲区，按「不确定时默认拒绝」停下");
        LoadRefusal refusal = refused.refusals().get(0);
        assertEquals("MIXIN_REQUIRED_TARGET_NOT_PROVEN_ABSENT", refusal.code(),
                "判不了的那一档必须原样带自己的码");
    }

    private static MixinPreflight.Result preflight(Path temp, Origin origin) throws IOException {
        UmIr.Mod mod = IrFixtures.mod(MOD_ID,
                List.of(IrFixtures.target(ABSENT, TICK, UmIr.InjectionStrategy.INJECT)));
        return new MixinPreflight().check(List.of(mod), registry(temp, origin));
    }

    /**
     * 只让两件事说出指定答案：{@code classCoverage}（这一档走不完整，保证「不靠覆盖率」）与
     * {@code targetOrigin}（本例的唯一变量）。解析仍交给真实实现，所以「类确实不存在」是真的。
     */
    private static InjectionTargetRegistry registry(Path temp, Origin origin) throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put(PRESENT.replace('.', '/') + ".class", classFile(PRESENT));
        JarInjectionTargetRegistry delegate =
                JarInjectionTargetRegistry.fromHostJar(ModJarBuilder.write(temp, "absent-origin-host.jar", entries));
        return new InjectionTargetRegistry() {
            @Override
            public ClassCoverage classCoverage(String targetClass) {
                return ClassCoverage.INCOMPLETE;
            }

            @Override
            public OptionalInt libraryJarCount() {
                return OptionalInt.of(0);
            }

            @Override
            public IndexSource indexSource() {
                return new IndexSource("class-directory", false);
            }

            @Override
            public Origin targetOrigin(String targetClass) {
                return origin;
            }

            @Override
            public Resolution resolve(String targetClass, String member) {
                return delegate.resolve(targetClass, member);
            }
        };
    }

    /** 合成真实字节码：只用来让宿主 jar 里有一个类，与目标类无关。 */
    private static byte[] classFile(String className) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER,
                className.replace('.', '/'), null, "java/lang/Object", null);
        MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC, "tick", "()V", null, null);
        method.visitCode();
        method.visitInsn(Opcodes.RETURN);
        method.visitMaxs(0, 1);
        method.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }
}
