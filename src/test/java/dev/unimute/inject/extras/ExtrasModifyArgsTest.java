package dev.unimute.inject.extras;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.inject.InjectionEngine;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;

/**
 * {@code @ModifyArgs} 的整条链：处理器收一个 {@code Args} 载体，改完整组实参按原顺序压回去。
 *
 * <p>判据是可观察的数值：宿主 {@code sum(a, b) = a * 10 + b}，处理器把第 0 格改成 7，于是
 * {@code compute(4)} 从 42 变成 72——只有「改完真的读回实参」才可能成立。
 *
 * <p>载体来自本仓垫片 {@code org.spongepowered...arg.Args}（构造器 {@code protected}），本层按上游
 * {@code ArgsClassGenerator} 的做法生成一个子类交付；用例顺带证明这个子类能被定义、被调用。
 */
class ExtrasModifyArgsTest {

    private static final String HOST = "bench/ArgsHost";
    private static final String MIXIN = "bench/ArgsMixin";
    private static final String ARGS = "org/spongepowered/asm/mixin/injection/invoke/arg/Args";

    @Test
    void theWholeArgumentListIsHandedToTheHandlerAndWrittenBack() throws Exception {
        byte[] mixin = ExtrasFixture.mixin(MIXIN)
                .target(HOST)
                .handler("swapFirst", "(L" + ARGS + ";)V", ExtrasFixture.MODIFY_ARGS,
                        annotation -> annotation.strings("method", "compute(I)I")
                                .at("INVOKE", "L" + HOST + ";sum(II)I"),
                        body -> {
                            body.visitVarInsn(Opcodes.ALOAD, 0);
                            body.visitInsn(Opcodes.ICONST_0);
                            body.visitIntInsn(Opcodes.BIPUSH, 7);
                            body.visitMethodInsn(Opcodes.INVOKESTATIC, "java/lang/Integer", "valueOf",
                                    "(I)Ljava/lang/Integer;", false);
                            body.visitMethodInsn(Opcodes.INVOKEVIRTUAL, ARGS, "set",
                                    "(ILjava/lang/Object;)V", false);
                            body.visitInsn(Opcodes.RETURN);
                        })
                .build();

        InjectionEngine.Outcome outcome = install(mixin);
        InjectionEngine.LedgerEntry row = outcome.ledger().stream()
                .filter(entry -> entry.kind().equals(ExtrasKind.MODIFY_ARGS.name()))
                .findFirst()
                .orElseThrow();
        assertEquals(InjectionEngine.Status.APPLIED, row.status(), row.describe() + " || " + row.detail());
        assertTrue(row.site().contains("1 处"), row.describe());
        assertTrue(outcome.ledger().stream().anyMatch(entry -> entry.site().startsWith("generated ")
                        && entry.detail().contains("MixinextrasArgs")),
                "生成了载体类就要有一行台账：" + outcome.ledger());

        assertEquals(72, runCompute(outcome, mixin),
                "第 0 格被改成 7：7*10 + 2 = 72（不注入是 4*10 + 2 = 42）");
    }

    // ------------------------------------------------------------------ 夹具

    private static byte[] fixtureHost() {
        return ExtrasFixture.hostWithConstructor(HOST)
                .method("sum", "(II)I", Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, body -> {
                    body.visitVarInsn(Opcodes.ILOAD, 0);
                    body.visitIntInsn(Opcodes.BIPUSH, 10);
                    body.visitInsn(Opcodes.IMUL);
                    body.visitVarInsn(Opcodes.ILOAD, 1);
                    body.visitInsn(Opcodes.IADD);
                    body.visitInsn(Opcodes.IRETURN);
                })
                .method("compute", "(I)I", Opcodes.ACC_PUBLIC, body -> {
                    body.visitVarInsn(Opcodes.ILOAD, 1);
                    body.visitInsn(Opcodes.ICONST_2);
                    body.visitMethodInsn(Opcodes.INVOKESTATIC, HOST, "sum", "(II)I", false);
                    body.visitInsn(Opcodes.IRETURN);
                })
                .build();
    }

    private static InjectionEngine.Outcome install(byte[] mixin) {
        Map<String, byte[]> hosts = new TreeMap<>();
        hosts.put(HOST, fixtureHost());
        hosts.put(ARGS, carrierShim());
        return ExtrasStage.install(
                new InjectionEngine.Outcome(Map.of(), List.of()),
                List.of(new InjectionEngine.MixinSource(MIXIN, mixin)),
                InjectionEngine.Targets.ofHosts(hosts));
    }

    /** \u57ab\u7247 {@code Args} \u7684\u5b57\u8282\uff1a\u4ece\u7f16\u8bd1\u4ea7\u7269\u91cc\u53d6\uff0c\u4e0d\u624b\u5199\u4e00\u4efd\u3002 */
    private static byte[] carrierShim() {
        try (InputStream stream = ExtrasFixture.class.getResourceAsStream("/" + ARGS + ".class")) {
            if (stream == null) {
                throw new IllegalStateException("\u7c7b\u8def\u5f84\u91cc\u6ca1\u6709 " + ARGS + ".class");
            }
            return stream.readAllBytes();
        } catch (java.io.IOException unreadable) {
            throw new IllegalStateException("\u8bfb\u4e0d\u5230 " + ARGS + ".class", unreadable);
        }
    }

    private static int runCompute(InjectionEngine.Outcome outcome, byte[] mixin) throws Exception {
        Map<String, byte[]> classes = new TreeMap<>();
        for (Map.Entry<String, byte[]> entry : outcome.transformedClasses().entrySet()) {
            classes.put(entry.getKey().replace('/', '.'), entry.getValue());
        }
        classes.put("bench.ArgsMixin", mixin);
        Class<?> host = Class.forName("bench.ArgsHost", true, ExtrasFixture.loaderOf(classes));
        Object instance = host.getDeclaredConstructor().newInstance();
        return (int) host.getMethod("compute", int.class).invoke(instance, 4);
    }
}
