package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.failure.HostCodes;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import net.fabricmc.loader.launch.common.FabricLauncher;
import net.fabricmc.loader.launch.common.FabricLauncherBase;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;

/**
 * {@code FabricLauncherBase} 里三个此前「声明了但一调就抛」的成员（P2 的 Fabric 一族）。
 *
 * <p>走的是产品那条路：先按真机顺序登记宿主加载器（{@link HostLoaderHandle#set}），再通过
 * {@code FabricLauncherBase.getLauncher()} 调——不直接调 {@link HostClassLoader} 的新方法，
 * 否则验的是「我这层写得对不对」，而不是「模组走到的那条路通不通」。
 *
 * <p>三条各自的两向都在：{@code isClassLoaded} 定义前后、{@code getClassByteArray} 原字节与变换后
 * （以及取不到时必须带 {@code HOST_CLASS_ABSENT} 折成 IOException）、{@code propose} 之后
 * 类路径里真的多了那一条 URL。
 */
class FabricLauncherMembersTest {

    private static final String SAMPLE = "probe/Sample";

    @AfterEach
    void clearHandle() {
        HostLoaderHandle.reset();
    }

    @Test
    void isClassLoadedAnswersForClassesThisLoaderDefined(@TempDir Path directory) throws Exception {
        Path jar = jar(directory.resolve("host.jar"), SAMPLE);

        try (HostClassLoader host = HostClassLoader.open(jar, Map.of())) {
            HostLoaderHandle.set(host);
            FabricLauncher launcher = FabricLauncherBase.getLauncher();

            assertFalse(launcher.isClassLoaded("probe.Sample"),
                    "还没定义就答 true，模组会跳过自己的初始化");

            host.loadClass("probe.Sample");

            assertTrue(launcher.isClassLoaded("probe.Sample"),
                    "已经定义了却答 false，模组会重复做一遍已经做过的事");
        }
    }

    @Test
    void getClassByteArrayGivesTheJarBytesAndTheBytesWeWouldDefine(@TempDir Path directory) throws Exception {
        Path jar = jar(directory.resolve("host.jar"), SAMPLE);
        byte[] inJar = classBytes(SAMPLE);

        try (HostClassLoader host = HostClassLoader.open(jar, Map.of())) {
            HostLoaderHandle.set(host);
            FabricLauncher launcher = FabricLauncherBase.getLauncher();

            byte[] raw = launcher.getClassByteArray("probe.Sample", false);
            byte[] transformed = launcher.getClassByteArray("probe.Sample", true);

            assertArrayEquals(inJar, raw,
                    "runTransformers=false 必须是 jar 里的原字节；返回变换后的会让调用方以为拿到了原件");
            assertArrayEquals(raw, transformed,
                    "探针类不在任何补丁/注入计划里，变换链应当是恒等——两份不同说明我们改了一份不该改的字节");
        }
    }

    /**
     * 「变换后」这一档必须真的拿**变换后**的字节——这是复查抓到的回归：两档共用一条来源链时，
     * {@code true} 返回的是原件 + 补丁链，注入改写被漏掉，而这个成员存在的意义正是不漏。
     *
     * <p>夹具走 {@code open(jar, transformed)}：把注入阶段的产物直接放进加载器，两档的差别就只有来源链本身。
     */
    @Test
    void getClassByteArrayTransformedDiffersFromTheJarBytesWhenInjectionRewroteIt(@TempDir Path directory)
            throws Exception {
        Path jar = jar(directory.resolve("host.jar"), SAMPLE);
        byte[] rewritten = classBytesWithExtraMethod(SAMPLE, "injectedByHost");

        try (HostClassLoader host = HostClassLoader.open(jar, Map.of(SAMPLE, rewritten))) {
            HostLoaderHandle.set(host);
            FabricLauncher launcher = FabricLauncherBase.getLauncher();

            assertArrayEquals(rewritten, launcher.getClassByteArray("probe.Sample", true),
                    "runTransformers=true 必须给注入改写后的那份；给原件等于把「我们改过」这件事抹掉");
            assertArrayEquals(classBytes(SAMPLE), launcher.getClassByteArray("probe.Sample", false),
                    "runTransformers=false 必须是 jar 里的原件，不能把改写后的当原件交出去");
        }
    }

    @Test
    void getClassByteArrayNamesACodedAbsenceInsteadOfAPlainIoFailure(@TempDir Path directory) throws Exception {
        Path jar = jar(directory.resolve("host.jar"), SAMPLE);

        try (HostClassLoader host = HostClassLoader.open(jar, Map.of())) {
            HostLoaderHandle.set(host);
            FabricLauncher launcher = FabricLauncherBase.getLauncher();

            IOException absent = assertThrows(IOException.class,
                    () -> launcher.getClassByteArray("probe.NotInAnyJar", false));
            assertTrue(absent.getMessage().contains(HostCodes.HOST_CLASS_ABSENT),
                    "取不到必须带码，否则报表里归不了类: " + absent.getMessage());
            assertTrue(absent.getMessage().contains("逐条查过："),
                    "证据行要真的逐条查过各来源: " + absent.getMessage());
        }
    }

    /**
     * {@code propose} 的判据是**那个 URL 里的类真的能被加载**，不是「URL 列在 getURLs() 里」。
     *
     * <p>第一版只断言了后者，而 `addURL` 本身就够让那条断言过——真正的缺陷（`findClass` 从不查这些
     * URL，于是「加了却加载不到」）反而不会红。现在多一层：propose 之后 {@code loadClass} 必须成功。
     */
    @Test
    void proposeMakesClassesInThatUrlActuallyLoadable(@TempDir Path directory) throws Exception {
        Path jar = jar(directory.resolve("host.jar"), SAMPLE);
        Path extra = jar(directory.resolve("extra.jar"), "probe/FromProposed");

        try (HostClassLoader host = HostClassLoader.open(jar, Map.of())) {
            HostLoaderHandle.set(host);
            FabricLauncher launcher = FabricLauncherBase.getLauncher();

            assertThrows(ClassNotFoundException.class, () -> host.loadClass("probe.FromProposed"),
                    "propose 之前这个类不该拿得到（夹具前提：它不在宿主 jar 里）");

            launcher.propose(extra.toUri().toURL());

            boolean listed = false;
            for (java.net.URL url : host.getURLs()) {
                if (url.toExternalForm().equals(extra.toUri().toURL().toExternalForm())) {
                    listed = true;
                }
            }
            assertTrue(listed, "propose 之后类路径里必须有这条 URL：说「加过了」而没加，模组会以为依赖已就位");
            assertTrue(host.loadClass("probe.FromProposed").getName().equals("probe.FromProposed"),
                    "只说「加了」不够：那条 URL 里的类必须真的定义得出来，否则就是旧注释否掉的那种「装作加了」");
        }
    }

    private static Path jar(Path target, String internalName) throws IOException {
        Files.createDirectories(target.getParent());
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(target))) {
            zip.putNextEntry(new ZipEntry(internalName + ".class"));
            zip.write(classBytes(internalName));
            zip.closeEntry();
        }
        return target;
    }

    private static byte[] classBytes(String internalName) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, internalName, null, "java/lang/Object", null);
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** 同一类，外加一个方法：用来当「注入阶段改写过的字节」（与原件逐字节不同）。 */
    private static byte[] classBytesWithExtraMethod(String internalName, String method) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, internalName, null, "java/lang/Object", null);
        writer.visitMethod(Opcodes.ACC_PUBLIC, method, "()V", null, null).visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }
}
