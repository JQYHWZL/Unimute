package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * 类形状第二批（第二节 26 条）的回归断言：**点名我们补上的每一条父类型/接口关系**。
 *
 * <p>形状错在链接期炸：缺接口 → 模组 {@code instanceof}/强转落空；父类不同 → 按上游父类型 {@code catch}
 * 抓不到、父类方法在我们这里不存在。每补一条，这里加一条断言钉住它——用运行期 {@code isAssignableFrom}
 * 读的是我们发出去的 {@code .class} 的 {@code interfaces}/{@code super} 表，正是模组链接时读的那一张。
 *
 * <p>为什么不并进既有的 {@link ShimClassShapeAlignedTest}：那是登记在册的冻结测试文件，层线程改它是能力红。
 * 新一批形状一律写进这个同路径的新文件。
 */
class ShimClassShapeSecondBatchTest {

    /** 上游 {@code Environment implements IEnvironment}：模组把一个 Environment 交给要 IEnvironment 的方法时判的就是它。 */
    @Test
    void environmentImplementsIEnvironment() {
        assertTrue(cpw.mods.modlauncher.api.IEnvironment.class
                        .isAssignableFrom(cpw.mods.modlauncher.Environment.class),
                "上游 Environment implements IEnvironment，我们没声明：FMLPaths.setup(IEnvironment) 这类签名会在链接期落空");
    }
}
