package dev.unimute.host.patch;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.net.URL;
import java.net.URLClassLoader;
import org.junit.jupiter.api.Test;

/**
 * 补丁层写出的字节**必须能被 JVM 校验**——这一条以前没有闸门，代价是真机事故。
 *
 * <h2>抓到的是什么</h2>
 *
 * <p>{@link UpstreamPatchLayer#hookConstructors} 会往 {@code MappedRegistry}（intermediary
 * {@code class_2370}）的每个构造器出口插一句 {@code markKnown()}，把「注册表一被造出来就进 KNOWN 集合」
 * 落在这个位置。它写回时用的是 {@code COMPUTE_MAXS}：只重算栈深，**原样搬运 {@code StackMapTable}**。
 * 插进去的指令让原有帧的 BCI 错位，其中一处正好落在声明「局部变量表是空的」那一档上，
 * 而那里紧接着是 {@code aload_0}——加载期就 {@code VerifyError: Bad local variable type}。
 *
 * <p>编译、静态检查、成员面比对三条闸门都看不见它：字节在编译之后才生成，类在真机才校验。
 * {@code classInitProbe} 看得见，但它只在完整构建里跑。
 *
 * <h2>判据</h2>
 *
 * <p>真的把补丁后的字节交给 JVM：用一个只加载这份字节的类加载器 {@code resolveClass} 它，
 * 链接（含校验）在这一步发生。父类里有 MC 的 jar 和我们自己的类，所以类型解析得到。
 * 校验失败会以 {@code VerifyError} 冒出来，本用例直接红——**不是**断言某个字符串。
 *
 * <p>注：{@code Class.forName(..., initialize = false)} 不跑静态初始化，所以本用例只证明「字节可验证」，
 * 不证明「跑起来对」——后者由 {@code classInitProbe} 与真机负责。
 */
class UpstreamPatchBytesVerifyTest {

    /** 被这条补丁改写的那个类（intermediary 名）。 */
    private static final String TARGET = "net/minecraft/class_2370";

    @Test
    void patchedMappedRegistryBytesPassJvmVerification() throws Exception {
        byte[] original = readFromHostJar(TARGET);
        assertNotNull(original, "宿主 jar 里必须有 " + TARGET + "：补丁面的目标类，缺了本用例就什么都没验"
                + "；repoRoot=" + repoRoot() + " cwd=" + java.nio.file.Path.of("").toAbsolutePath());

        // 装「全量需求」：不装的话 apply 直接原样返回，本用例就变成「校验了一份没改过的字节」——
        // 那种绿是假绿（第一次写这条用例时就撞上过：把 writer 退回 COMPUTE_MAXS 它照样绿）。
        UpstreamPatchLayer.install(UpstreamPatchDemand.Plan.all());
        byte[] patched = UpstreamPatchLayer.apply(TARGET, original);
        assertTrue(patched.length > 0, "补丁层给出的字节不能是空的");
        assertTrue(!java.util.Arrays.equals(patched, original),
                "补丁必须真的改了这份字节（否则测的是原版字节，绿得没有意义）");

        ClassLoader parent = definingLoader();
        try (VerifyingLoader loader = new VerifyingLoader(parent, TARGET, patched)) {
            Class<?> linked = Class.forName(TARGET.replace('/', '.'), false, loader);
            assertNotNull(linked, "补丁后的类必须能被链接（校验在这一步）");
            assertTrue(linked.getDeclaredMethods().length > 0, "链接之后至少能读成员表");
        }
    }

    /** 只负责把这份字节定义出来；其它一切（含 MC 类型）都问父加载器。 */
    private static final class VerifyingLoader extends URLClassLoader {

        private final String name;

        private final byte[] bytes;

        private VerifyingLoader(ClassLoader parent, String internalName, byte[] bytes) {
            super(new URL[0], parent);
            this.name = internalName.replace('/', '.');
            this.bytes = bytes;
        }

        /**
         * 目标类**子优先**：默认的父优先委派会从父加载器取到那份**没打过补丁的原版类**，
         * 于是校验的是原版字节、我们改的那份永远没被加载——那种绿是假绿（实测过：writer 退回旧实现也照样绿）。
         */
        @Override
        protected Class<?> loadClass(String requested, boolean resolve) throws ClassNotFoundException {
            if (!requested.equals(this.name)) {
                return super.loadClass(requested, resolve);
            }
            synchronized (getClassLoadingLock(requested)) {
                Class<?> loaded = findLoadedClass(requested);
                if (loaded == null) {
                    loaded = defineClass(requested, this.bytes, 0, this.bytes.length);
                }
                if (resolve) {
                    resolveClass(loaded);
                }
                return loaded;
            }
        }

        @Override
        public InputStream getResourceAsStream(String resource) {
            if (resource.equals(this.name.replace('.', '/') + ".class")) {
                return new java.io.ByteArrayInputStream(this.bytes);
            }
            return super.getResourceAsStream(resource);
        }
    }

    /** 父加载器：宿主 jar + 本线程的类路径（够解析 MC 类型与我们的类）。 */
    private static ClassLoader definingLoader() {
        return UpstreamPatchBytesVerifyTest.class.getClassLoader();
    }

    /**
     * 从仓里的宿主 jar 读一份原始字节：先看 {@code -Dunimute.repoRoot}，再从工作目录往上找 {@code libs/}。
     *
     * <p>不依赖测试运行期的类路径：那份 MC jar 是 {@code testCompileOnly}（见 {@code build.gradle}），
     * 运行期并不在 classpath 上——而本用例要的正是**磁盘上那份原始字节**，从文件读反而更贴题。
     */
    private static byte[] readFromHostJar(String internalName) throws Exception {
        java.nio.file.Path repo = repoRoot();
        if (repo == null) {
            return null;
        }
        java.nio.file.Path jar = repo.resolve("libs/minecraft-1.20.1-intermediary.jar");
        if (!java.nio.file.Files.isRegularFile(jar)) {
            throw new IllegalStateException("宿主 jar 不在：" + jar + " exists=" + java.nio.file.Files.exists(jar));
        }
        try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(jar.toFile())) {
            java.util.zip.ZipEntry entry = zip.getEntry(internalName + ".class");
            if (entry == null) {
                throw new IllegalStateException("宿主 jar 里没有 " + internalName + "：" + jar);
            }
            try (InputStream input = zip.getInputStream(entry)) {
                return input.readAllBytes();
            }
        }
    }

    private static java.nio.file.Path repoRoot() {
        String configured = System.getProperty("unimute.repoRoot");
        if (configured != null && !configured.isBlank()) {
            java.nio.file.Path root = java.nio.file.Path.of(configured).toAbsolutePath();
            if (java.nio.file.Files.isDirectory(root.resolve("libs"))) {
                return root;
            }
        }
        java.nio.file.Path directory = java.nio.file.Path.of("").toAbsolutePath();
        while (directory != null) {
            if (java.nio.file.Files.isDirectory(directory.resolve("libs"))) {
                return directory;
            }
            directory = directory.getParent();
        }
        return null;
    }
}
