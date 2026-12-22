package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import net.minecraftforge.server.permission.nodes.PermissionDynamicContextKey;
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

    /**
     * 上游 {@code PermissionDynamicContextKey} 是 {@code extends java.lang.Record} 的 record，
     * 组件依次为 {@code (Class typeToken, String name, Function serializer)}。我们是普通类，
     * {@code Record.class.isAssignableFrom} 一律落空——模组按 Record 处理（如序列化框架）会走错分支。
     */
    @Test
    void permissionDynamicContextKeyIsRecordWithUpstreamComponents() {
        assertTrue(Record.class.isAssignableFrom(PermissionDynamicContextKey.class),
                "上游 PermissionDynamicContextKey extends java.lang.Record，我们不是 record");
        RecordComponent[] components = PermissionDynamicContextKey.class.getRecordComponents();
        assertArrayEquals(new String[] {"typeToken", "name", "serializer"},
                Arrays.stream(components).map(RecordComponent::getName).toArray(String[]::new),
                "record 组件必须与上游规范构造器 (Class, String, Function) 一一对应");
    }

    /** 上游 {@code ServerStatusPing$ChannelData} 是 record，组件 {@code (ResourceLocation res, String version, boolean required)}。 */
    @Test
    void serverStatusPingChannelDataIsRecord() {
        assertTrue(Record.class.isAssignableFrom(net.minecraftforge.network.ServerStatusPing.ChannelData.class),
                "上游 ServerStatusPing$ChannelData extends java.lang.Record，我们不是 record");
        assertArrayEquals(new String[] {"res", "version", "required"},
                Arrays.stream(net.minecraftforge.network.ServerStatusPing.ChannelData.class.getRecordComponents())
                        .map(RecordComponent::getName).toArray(String[]::new),
                "record 组件必须与上游一一对应");
    }

    /** 上游 {@code LocalVariableDiscriminator$Context implements PrettyPrinter$IPrettyPrintable}。 */
    @Test
    void localVariableDiscriminatorContextImplementsPrettyPrintable() {
        assertTrue(org.spongepowered.asm.util.PrettyPrinter.IPrettyPrintable.class
                        .isAssignableFrom(org.spongepowered.asm.mixin.injection.modify.LocalVariableDiscriminator.Context.class),
                "上游 Context implements PrettyPrinter$IPrettyPrintable，我们没声明：丢进 PrettyPrinter.add 时判型会落空");
    }
}
