package dev.unimute.preflight.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.CapabilityGapCodes;
import dev.unimute.preflight.InjectionTargetRegistry.Resolution;
import dev.unimute.testsupport.ModJarBuilder;
import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 通配量词（{@code *} / {@code +}）在**消费点**的处置：同名全部重载、全部应用，不是缺口。
 *
 * <p>上游 {@code MemberInfo.matches} 用名字全等，量词只决定「零命中算不算失败」：
 * {@code *} 允许零命中，{@code +} 要求至少一个。这一组用例钉住注册表这条消费路径真的按它走：
 *
 * <ul>
 *   <li>{@code *} / {@code +} / {@code m*} / {@code m+} → 命中集合（一条 {@code Resolved}、多条
 *       {@code Multiple}），不再落 {@code MIXIN_TARGET_WILDCARD_UNSUPPORTED}；</li>
 *   <li>{@code zzz*} / {@code zzz+} 零命中 → 成员缺席码（不是「我们不支持通配」）；</li>
 *   <li>{@code m(} 这种括号不闭合 → 仍是 {@code MIXIN_TARGET_MEMBER_MALFORMED}（模组写错了，硬拒）；</li>
 *   <li>裸名 {@code tick} → 照旧对着宿主方法表解析，不在这层按形态判死。</li>
 * </ul>
 */
class WildcardSelectorGapTest {

    /** 宿主样本：两个同名不同描述符的方法，让通配真的有多个落点。 */
    public static final class SampleHost {
        public void m() {}

        public void m(int value) {}

        public void tick() {}
    }

    @Test
    void quantifierSelectorsResolveToTheirMatchesInsteadOfAGap(@TempDir Path temp) throws IOException {
        JarInjectionTargetRegistry registry = registry(temp);

        for (String selector : List.of("m*", "m+")) {
            Resolution.Multiple multiple = assertInstanceOf(
                    Resolution.Multiple.class, registry.resolve(SampleHost.class.getName(), selector),
                    "同名两个重载必须全部交出去: " + selector);
            assertEquals(2, multiple.count(), "m()V 与 m(I)V 都要命中: " + selector);
        }
        for (String selector : List.of("*", "+")) {
            Resolution.Multiple all = assertInstanceOf(
                    Resolution.Multiple.class, registry.resolve(SampleHost.class.getName(), selector),
                    "裸量词的名字为空，含义是全部成员（含构造器）: " + selector);
            List<String> members = all.matches().stream().map(m -> m.name() + m.descriptor()).toList();
            assertTrue(members.containsAll(List.of("m()V", "m(I)V", "tick()V")),
                    "方法一个都不许漏: " + members);
            assertTrue(members.contains("<init>()V"),
                    "上游 name=null 时构造器也匹配；这条与显式写 <init> 的差别留给注入层判: " + members);
        }
    }

    @Test
    void zeroMatchIsMemberAbsenceNotAWildcardCapabilityGap(@TempDir Path temp) throws IOException {
        JarInjectionTargetRegistry registry = registry(temp);

        for (String selector : List.of("zzz*", "zzz+")) {
            Resolution.Unresolved unresolved = assertInstanceOf(
                    Resolution.Unresolved.class, registry.resolve(SampleHost.class.getName(), selector));
            assertEquals(
                    CapabilityGapCodes.Code.MIXIN_TARGET_MEMBER_UNRESOLVED.code(),
                    unresolved.refusal().code(),
                    "零命中说的是「宿主里没有这个同名方法」，不是「我们不支持通配」: " + selector);
            assertTrue(unresolved.refusal().detail().contains("zzz"),
                    "证据里要带选择器原文: " + unresolved.refusal().detail());
        }
    }

    @Test
    void genuinelyBrokenSyntaxStillRefusesWithTheMalformedCode(@TempDir Path temp) throws IOException {
        JarInjectionTargetRegistry registry = registry(temp);

        Resolution.Unresolved unresolved = assertInstanceOf(
                Resolution.Unresolved.class, registry.resolve(SampleHost.class.getName(), "m("));

        assertEquals(
                CapabilityGapCodes.Code.MIXIN_TARGET_MEMBER_MALFORMED.code(),
                unresolved.refusal().code(),
                "括号不闭合是模组写错了，这条不许跟着通配一起放宽");
    }

    @Test
    void bareNameStillResolvesAgainstTheHostMethodTable(@TempDir Path temp) throws IOException {
        JarInjectionTargetRegistry registry = registry(temp);

        Resolution.Resolved resolved = assertInstanceOf(
                Resolution.Resolved.class,
                registry.resolve(SampleHost.class.getName(), "tick"),
                "裸名要对着宿主方法表解析，不是在这一层按形态判死");
        assertEquals("tick()V", resolved.member());
    }

    private static JarInjectionTargetRegistry registry(Path directory) throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        String internal = SampleHost.class.getName().replace('.', '/');
        entries.put(internal + ".class", ModJarBuilder.classBytes(SampleHost.class.getName()));
        return JarInjectionTargetRegistry.fromHostJar(ModJarBuilder.write(directory, "host.jar", entries));
    }
}
