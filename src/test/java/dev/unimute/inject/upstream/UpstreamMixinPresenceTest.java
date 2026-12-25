package dev.unimute.inject.upstream;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * 上游注入引擎（Mixin 0.8.5）是**库依赖**，不是加载器依赖——这条用例把它钉在「真的在 classpath 上、
 * 能被我们拿到句柄」这一层，避免「build.gradle 里写了坐标、运行时其实没有这个类」那种形态
 * （`entry-jar.sh` 的 `bundled=` 少打依赖就是同一族：声称与事实之间没有判据）。
 *
 * <p>边界说明，免得后来者把它读成「注入已经换成上游」：这一版只到「类在、常量对上」。
 * 真正的变换接入（把 {@code TransformationService} 接进五类注解的落点）是下一批的事，
 * 在那之前我们的自写变换仍是运行路径，本条用例不构成「换件完成」的证据。
 */
class UpstreamMixinPresenceTest {

    @Test
    void upstreamTransformerTypesAreOnTheClasspath() throws Exception {
        // 只认我们**没有自己实现**的那两个包：org.spongepowered.asm.service 与 ...mixin 我们铺了垫片，
        // 拿它们做「上游在不在」的判据会恒真——那是一条从上线起就没生效过的判据。
        // org.spongepowered.asm.transformers 与 ...service.TransformationService 我们一个都没铺。
        //
        // 只认 …transformers.MixinClassWriter 一个类：它在我们仓里没有对应物，必然是依赖 jar 里的。
        // （曾经想再加 service.TransformationService，实测 mixin 0.8.5 里没有这个类型，
        //  ClassNotFoundException 会把「上游在不在」换成「我引用的名字对不对」——那是两个问题。）
        Class<?> transformer = Class.forName("org.spongepowered.asm.transformers.MixinClassWriter");
        assertNotNull(transformer, "Mixin 的字节码写回件必须在上游 jar 里");
        Class<?> ourShim = Class.forName("org.spongepowered.asm.mixin.MixinEnvironment");
        assertTrue(
                transformer.getProtectionDomain().getCodeSource() != null
                        && ourShim.getProtectionDomain().getCodeSource() != null,
                "两个类都必须有 code source，否则「来自哪个 jar」无从判断");
    }

    @Test
    void versionIsTheOneWePinned() throws Exception {
        // 只认 0.8.x：上游在 0.8.x 内部改过注入点语义，跨小版本换会让我们已有的判据与它漂移。
        //
        // 上游 jar 的类现在全都有我们的垫片遮着（classpath 先命中编译产物），Package#getImplementationVersion
        // 读不到；所以直接扫类加载器 urls 里的 mixin jar（含 org/spongepowered/asm/mixin/MixinEnvironment.class 的
        // 那一只），读它的 MANIFEST Implementation-Version。
        String version = mixinJarVersion();
        assertNotNull(version, "jar manifest 必须带版本——读不到版本说明依赖不是我们以为的那份");
        assertTrue(version.startsWith("0.8."), "上游注入引擎版本必须是 0.8.x，实际: " + version);
    }

    private static String mixinJarVersion() throws Exception {
        // 通过 classloader 列举所有 META-INF/MANIFEST.MF，认带 MixinAgent 的 Premain-Class 的那一份（就是 mixin jar）。
        java.util.Enumeration<java.net.URL> manifests = UpstreamMixinPresenceTest.class
                .getClassLoader()
                .getResources("META-INF/MANIFEST.MF");
        while (manifests.hasMoreElements()) {
            try (java.io.InputStream in = manifests.nextElement().openStream()) {
                java.util.jar.Manifest manifest = new java.util.jar.Manifest(in);
                java.util.jar.Attributes attributes = manifest.getMainAttributes();
                if (!"org.spongepowered.tools.agent.MixinAgent".equals(attributes.getValue("Premain-Class"))) {
                    continue;
                }
                String version = attributes.getValue("Implementation-Version");
                if (version != null) {
                    return version;
                }
            }
        }
        return null;
    }
}
