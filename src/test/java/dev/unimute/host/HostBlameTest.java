package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.FailureKind;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * 归因判据的唯一变量是<b>抛出位置在谁那边</b>。
 *
 * <p>两条用例的异常链结构完全相同（外层 {@code ExceptionInInitializerError}，内层一个普通异常、
 * 帧数一样、消息一样），差别只有一处：最深那一帧落在我们的垫片包里，还是落在模组自己的包里。
 * 前者必须认领成我方债，后者才允许记模组缺陷。
 *
 * <p>为什么不能用「链里出现过我们的帧」：整条调用链是我们起的（反射 + 执行器 + 类加载器），
 * 任何一次模组失败都会「链里有我们的帧」——拿它判等于把所有模组缺陷都认领成我们的债。
 */
class HostBlameTest {

    @Test
    void aThrowSiteInsideOurShimIsOurDebt() {
        Throwable thrown = initializerFailure(frame("org.apache.logging.log4j.util.Strings", "isEmpty"));

        Optional<String> evidence = HostBlame.ourEvidence(thrown);

        assertTrue(evidence.isPresent(), "抛出点在我们垫片里，必须认出是我方：" + evidence);
        assertTrue(evidence.get().contains("org.apache.logging.log4j.util.Strings"),
                () -> "证据要点名抛出点，读的人才不用去猜：" + evidence);
        assertEquals(FailureKind.LOADER_DEFECT, HostFailure.refuseLoaderGap(
                        "entrypoint", HostFailure.SHIM_MEMBER_UNIMPLEMENTED, "CLS-022",
                        "probe", "probe").attribution().kind(),
                "我方这条归因必须落 LOADER_DEFECT");
    }

    @Test
    void aThrowSiteInsideTheModItselfStaysAModDefect() {
        Throwable thrown = initializerFailure(frame("com.example.solmaid.SolMaidMod", "onInitialize"));

        assertFalse(HostBlame.ourEvidence(thrown).isPresent(),
                "抛出点在模组类里时不许认领成我方：" + HostBlame.ourEvidence(thrown));
        assertEquals(FailureKind.MOD_DEFECT, HostFailure.refuseModDefect(
                        "solmaid", HostFailure.MOD_CLASS_INIT_FAILED, "CLS-022", "probe", java.util.List.of()).attribution().kind(),
                "模组这条归因必须落 MOD_DEFECT");
    }

    /** 我方标记串命中即我方——即使帧落在反射里（真机上静态初始化失败的外层帧全在反射中）。 */
    @Test
    void ourMarkerInTheMessageIsEnoughEvenWhenTheFramesAreReflective() {
        Throwable inner = new UnsupportedOperationException(
                "SHIM_MEMBER_UNIMPLEMENTED owner=org.apache.logging.log4j.util.Strings "
                        + "member=isEmpty(Ljava/lang/CharSequence;)Z capability=stub");
        inner.setStackTrace(new StackTraceElement[] {
            new StackTraceElement("jdk.internal.reflect.DirectMethodHandleAccessor", "invoke", null, -1)
        });
        Throwable thrown = new ExceptionInInitializerError(inner);

        assertTrue(HostBlame.ourEvidence(thrown).isPresent(), "消息带我方标记时必须认出是我方");
    }

    private static Throwable initializerFailure(StackTraceElement innermost) {
        // 外层与内层的帧都先塞成反射/执行器：这是真机形态，也是「只看第一层会判错」的原因。
        StackTraceElement[] wrappers = {
            new StackTraceElement("dev.unimute.host.EntrypointInvoker", "aware", null, -1),
            new StackTraceElement("jdk.internal.reflect.DirectMethodHandleAccessor", "invoke", null, -1)
        };
        RuntimeException inner = new RuntimeException("入口点初始化时抛出");
        inner.setStackTrace(new StackTraceElement[] {innermost});
        ExceptionInInitializerError thrown = new ExceptionInInitializerError(inner);
        thrown.setStackTrace(wrappers);
        return thrown;
    }

    private static StackTraceElement frame(String className, String methodName) {
        return new StackTraceElement(className, methodName, className.replace('.', '/') + ".java", 42);
    }
}
