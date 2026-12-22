package dev.unimute.inject.arg;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.inject.InjectionEngine;
import dev.unimute.inject.LedgerCodes;
import dev.unimute.inject.extras.ExtrasFixture;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;

/**
 * {@code @ModifyArgs} 的台账只有一条：extras 那条 APPLIED，不再有实参族的「定位到了、我们没实现」。
 *
 * <p>此前这条用例钉的是 `Status.LOCATED` + {@code ARG_TRANSFORM_UNIMPLEMENTED}。那条降级在
 * `ArgTransform` 里，而整组实参的改写其实早就由 `ExtrasTransform#modifyArgs` 做完——于是同一条声明在
 * 台账上两行，一行说「没实现」、一行说「已应用」。判据方向反过来：<b>假的那一行必须不存在</b>，
 * 真的那一行必须带改写后的字节。
 *
 * <p>Mixin 与宿主都用 {@code ExtrasFixture} 造：{@code ArgFixture} 写的 {@code at} 形态是给实参族读的，
 * extras 的扫描器读不到它（会落 `AT_MISSING`）——这条用例要验的是 extras 那条路，夹具就必须是它能读的形状。
 */
class ModifyArgsLedgerRowTest {

    private static final String HOST = "com/example/host/RenderBridge";
    private static final String MIXIN = "com.example.mixin.RenderMixin";
    private static final String ARGS = "org/spongepowered/asm/mixin/injection/invoke/arg/Args";

    private static byte[] host() {
        return ExtrasFixture.hostWithConstructor(HOST)
                .method("mix", "(II)V", Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC,
                        body -> body.visitInsn(Opcodes.RETURN))
                .method("call", "()V", Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, body -> {
                    body.visitInsn(Opcodes.ICONST_1);
                    body.visitInsn(Opcodes.ICONST_2);
                    body.visitMethodInsn(Opcodes.INVOKESTATIC, HOST, "mix", "(II)V", false);
                    body.visitInsn(Opcodes.RETURN);
                })
                .build();
    }

    private static byte[] mixin() {
        return ExtrasFixture.mixin(MIXIN)
                .target(HOST)
                .handler("onArgs", "(L" + ARGS + ";)V", ExtrasFixture.MODIFY_ARGS,
                        annotation -> annotation.strings("method", "call()V")
                                .at("INVOKE", "L" + HOST + ";mix(II)V"),
                        body -> body.visitInsn(Opcodes.RETURN))
                .build();
    }

    @Test
    void modifyArgsHasExactlyOneLedgerRowAndItIsTheExtrasRewrite() {
        InjectionEngine.Outcome outcome = InjectionEngine.apply(
                List.of(new InjectionEngine.MixinSource(MIXIN, mixin())), targets());

        assertTrue(outcome.ledger().stream()
                        .noneMatch(entry -> LedgerCodes.ARG_TRANSFORM_UNIMPLEMENTED.equals(entry.code())),
                "实参族不再产出这条假行（改写由 extras 做）：" + outcome.ledger());
        assertTrue(outcome.ledger().stream()
                        .noneMatch(entry -> entry.status() == InjectionEngine.Status.LOCATED
                                && "ModifyArgs".equals(entry.annotation())),
                "也不许留一条「定位到了、没实现」：" + outcome.ledger());

        List<InjectionEngine.LedgerEntry> applied = outcome.ledger().stream()
                .filter(entry -> "ModifyArgs".equals(entry.annotation())
                        && entry.status() == InjectionEngine.Status.APPLIED)
                .toList();
        assertTrue(applied.stream().anyMatch(entry -> !entry.site().startsWith("generated ")),
                "整组实参的改写必须落成一条带落点的 APPLIED：" + outcome.ledger());
        assertTrue(applied.stream().anyMatch(entry -> entry.site().startsWith("generated ")),
                "生成的实参载体子类也要有一行：" + outcome.ledger());
        assertTrue(outcome.transformedClasses().containsKey(HOST),
                "记了 APPLIED 就必须交回改写后的字节");

        assertEquals(0, outcome.ledger().stream()
                        .filter(entry -> "ModifyArgs".equals(entry.annotation())
                                && entry.status() != InjectionEngine.Status.APPLIED)
                        .count(),
                "@ModifyArgs 在台账上只该有 APPLIED / 生成载体两类行：" + outcome.ledger());
    }

    private static InjectionEngine.Targets targets() {
        Map<String, byte[]> hosts = new TreeMap<>();
        hosts.put(HOST, host());
        hosts.put(ARGS, carrierShim());
        return InjectionEngine.Targets.ofHosts(hosts);
    }

    /** 垫片 {@code Args} 的字节：从编译产物里取，不手写一份。 */
    private static byte[] carrierShim() {
        try (InputStream stream = ModifyArgsLedgerRowTest.class.getResourceAsStream("/" + ARGS + ".class")) {
            if (stream == null) {
                throw new IllegalStateException("类路径里没有 " + ARGS + ".class");
            }
            return stream.readAllBytes();
        } catch (java.io.IOException unreadable) {
            throw new IllegalStateException("读不到 " + ARGS + ".class", unreadable);
        }
    }
}
