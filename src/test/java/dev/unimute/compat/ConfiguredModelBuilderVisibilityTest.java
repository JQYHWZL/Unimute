package dev.unimute.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import net.minecraftforge.client.model.generators.ConfiguredModel;
import net.minecraftforge.client.model.generators.MultiPartBlockStateBuilder;
import org.junit.jupiter.api.Test;

/**
 * 垫片的成员可见性必须与上游一致——**比上游宽松同样是缺陷**。
 *
 * <p>事故（2026-12-18，{@code reports/upstream-static-audit.md} 第二条）：我们把握着
 * {@link ConfiguredModel#builder(MultiPartBlockStateBuilder)} 写成了 {@code public static}，
 * 而上游 {@code javap -p} 原文是 {@code static …builder(MultiPartBlockStateBuilder)}（包私有）。
 * 后果不是我们崩，而是**模组作者会写出在上游编译不过的代码**：在我们这儿能过、换回真 Forge 就红。
 * 这类差异在「能不能加载」上看不出来，只能靠逐成员对拍可见性。
 *
 * <p>判据两个方向都做：该是包私有的那个入口**不许是 public**；该是 public 的无参入口**必须是 public**
 * ——只做一边会让这条判据变成常量（永远为真或永远为假都看不出来）。
 */
class ConfiguredModelBuilderVisibilityTest {

    @Test
    void multipartBuilderEntryIsPackagePrivateLikeUpstream() throws NoSuchMethodException {
        Method method = ConfiguredModel.class.getDeclaredMethod(
                "builder", MultiPartBlockStateBuilder.class);
        assertFalse(Modifier.isPublic(method.getModifiers()),
                "builder(MultiPartBlockStateBuilder) 必须是包私有：上游 javap -p 原文没有 public，"
                        + "写成 public 会让模组写出上游编译不过的代码");
        assertFalse(Modifier.isProtected(method.getModifiers()),
                "builder(MultiPartBlockStateBuilder) 也不是 protected");
        assertTrue(Modifier.isStatic(method.getModifiers()),
                "builder(MultiPartBlockStateBuilder) 必须是 static（上游就是 static）");
    }

    @Test
    void noArgBuilderStaysPublic() throws NoSuchMethodException {
        Method method = ConfiguredModel.class.getDeclaredMethod("builder");
        assertTrue(Modifier.isPublic(method.getModifiers()),
                "无参 builder() 是模组唯一能用的入口，必须 public（上游就是 public static）");
        assertTrue(Modifier.isStatic(method.getModifiers()), "无参 builder() 必须是 static");
    }
}
