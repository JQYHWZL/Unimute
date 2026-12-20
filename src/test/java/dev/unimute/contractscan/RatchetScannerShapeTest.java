package dev.unimute.contractscan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.contract.ClauseRegistry;
import dev.unimute.contract.TestFreezeSurface;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 棘轮扫描器的形态用例：**参数化用例与非 public 用例必须被数到**，注释里提到的方法名必须不被数到。
 *
 * <p>为什么单开一类：棘轮漏掉一条用例不会报错，它只会让「只许增不许减」对那一整类用例静默失效——
 * 而静默失效比报错贵得多，因为下一个改的人看到的是绿的。旧判据是
 * {@code packageSource.contains("void " + name + "(")} / 行级 awk，实测在
 * {@code convert/FabricDeclarationParsingTest} 上漏掉了 {@code @CsvSource({…})} 多行参数块后面那个
 * 参数化用例（本类最后一条用例拿真实文件钉住它）。
 *
 * <p>本类的样本是**字符串字面量里的 Java 源码**，不是仓内真文件——因为它要证明的正是「形状」这件事：
 * 同样一条用例，换一种写法就必须仍然被数到。
 */
class RatchetScannerShapeTest {

    /** 正例基准：普通 {@code @Test public void}。扫描器不认识这一条，后面的都不必谈。 */
    @Test
    void aPlainPublicTestIsCounted() {
        String source = String.join("\n",
                "class Sample {",
                "    @Test",
                "    public void plainCase() {",
                "    }",
                "}");

        assertEquals(List.of("plainCase"), TestFreezeSurface.testMethodNames(source));
    }

    /**
     * 反例一（真的是反例）：{@code @ParameterizedTest} 后面跟一个多行参数块，方法名在参数块之后。
     *
     * <p>旧的行级扫描在这里把 {@code "main, INIT, …"} 那几行当成「注解块结束」，于是整条用例消失。
     */
    @Test
    void aParameterizedTestWithAMultilineArgumentBlockIsCounted() {
        String source = String.join("\n",
                "class Sample {",
                "    @ParameterizedTest(name = \"{0}\")",
                "    @CsvSource({",
                "        \"main, INIT, onInitialize, ()V, net.fabricmc.api.ModInitializer\",",
                "        \"client, CLIENT_INIT, onInitializeClient, ()V, net.fabricmc.api.ClientModInitializer\"",
                "    })",
                "    void eachWhitelistedKeyMapsToItsSlot(String a, String b) {",
                "    }",
                "}");

        assertEquals(List.of("eachWhitelistedKeyMapsToItsSlot"), TestFreezeSurface.testMethodNames(source));
    }

    /** 反例二：JUnit 5 允许包可见与 private 的测试方法，两者都必须被数到。 */
    @Test
    void packagePrivateAndPrivateTestsAreCounted() {
        String source = String.join("\n",
                "class Sample {",
                "    @Test",
                "    void packagePrivateCase() {",
                "    }",
                "",
                "    @Test",
                "    private static void privateStaticCase() {",
                "    }",
                "}");

        assertEquals(List.of("packagePrivateCase", "privateStaticCase"), TestFreezeSurface.testMethodNames(source));
    }

    /** 反例三：注解与方法声明同一行（老 awk 的 {@code want = 1; next} 会把这一行整行跳过）。 */
    @Test
    void anAnnotationOnTheSameLineAsTheDeclarationIsCounted() {
        String source = String.join("\n", "class Sample {", "    @Test void sameLineCase() {", "    }", "}");

        assertEquals(List.of("sameLineCase"), TestFreezeSurface.testMethodNames(source));
    }

    /** 反例四：签名跨行（{@code void} 与参数各占一行）。 */
    @Test
    void aSignatureSplitAcrossLinesIsCounted() {
        String source = String.join("\n",
                "class Sample {",
                "    @Test",
                "    void splitSignatureCase(",
                "            String scenario,",
                "            int expected) {",
                "    }",
                "}");

        assertEquals(List.of("splitSignatureCase"), TestFreezeSurface.testMethodNames(source));
    }

    /**
     * 反方向的反例：名字只出现在注释、Javadoc、字符串里时**不算数**。
     *
     * <p>这一条防的是另一种静默：用例删了、名字留在文档里，{@code contains(...)} 照样绿。
     */
    @Test
    void aNameMentionedOnlyInCommentsOrStringsIsNotCounted() {
        String source = String.join("\n",
                "class Sample {",
                "    // 这一条曾经叫 void removedCase(，删于 2026-12-20",
                "    /** 参见 {@code void alsoRemovedCase(} */",
                "    String note = \"void stringMentionedCase(\";",
                "}");

        assertTrue(TestFreezeSurface.testMethodNames(source).isEmpty(),
                "注释与字符串里提到的名字不是声明: " + TestFreezeSurface.testMethodNames(source));
        assertFalse(TestFreezeSurface.declaresTestMethod(source, "removedCase"));
        assertFalse(TestFreezeSurface.declaresTestMethod(source, "alsoRemovedCase"));
        assertFalse(TestFreezeSurface.declaresTestMethod(source, "stringMentionedCase"));
    }

    /** 没有测试注解的私有助手方法不算测试：棘轮数的是用例，不是方法。 */
    @Test
    void anUnannotatedHelperIsNotCounted() {
        String source = String.join("\n",
                "class Sample {",
                "    @Test",
                "    void realCase() {",
                "    }",
                "",
                "    private static void helper(String value) {",
                "    }",
                "}");

        assertEquals(List.of("realCase"), TestFreezeSurface.testMethodNames(source));
        assertFalse(TestFreezeSurface.declaresTestMethod(source, "helper"));
    }

    /**
     * 真文件对账：树上那份 {@code @CsvSource} 参数化用例必须被数到，且棘轮里必须登记着它。
     *
     * <p>这条是「扫描器漏数」与「棘轮登记」之间的接线：扫描器认得出来、棘轮里却没有，说明扫描器只在
     * 判红的那一侧是新的；反过来棘轮里有、扫描器认不出，会误报「用例消失了」。
     */
    @Test
    void theRealMultilineParameterizedCaseIsCountedAndRegistered() throws IOException {
        Path repository = ClauseRegistry.resolveRepositoryRoot();
        Path file = repository.resolve("src/test/java/dev/unimute/convert/FabricDeclarationParsingTest.java");
        String source = Files.readString(file);
        String method = "eachWhitelistedEntrypointKeyMapsToItsSlotContract";

        assertTrue(TestFreezeSurface.declaresTestMethod(source, method),
                "多行 @CsvSource 后面的参数化用例必须被数到");

        TestFreezeSurface.Ratchet ratchet = TestFreezeSurface.readRatchet(repository);
        assertTrue(ratchet.packages().get("dev/unimute/convert").tests().contains(method),
                "扫描器认得出来，棘轮里也必须登记着它：" + method);
    }
}
