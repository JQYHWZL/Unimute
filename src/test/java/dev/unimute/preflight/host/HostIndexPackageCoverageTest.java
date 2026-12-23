package dev.unimute.preflight.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;

/**
 * 索引产物对源 jar 的**逐包**覆盖：少一个类就失败，并列出差额清单（哪个包、少哪几个类名）。
 *
 * <p>为什么光有总数不够：2026-12-16 有一次读数拿 {@code com/mojang/blaze3d/**} 的包路径两边相减，
 * 得出「索引少收了 116 个类」，而源 jar 的类总数与产物完全相同、一个都没少——
 * 少的不是类，是**命名空间没换**：{@code com/mojang/blaze3d/platform/NativeImage} 在 intermediary 里
 * 叫 {@code net/minecraft/class_1011}（Fabric 官方 tiny 表逐行可查）。总数相同、包路径不同，两栏都指向
 * 「看着像缺口、其实是拿两套名字比大小」。
 *
 * <p>所以这张表按**投影后**的包记账，两侧口径都写在产物的记账表里；而闸门本身有两栏，缺一不可：
 * 逐类回答「少的是谁」，逐包回答「这个包收全了没有」。只做逐包会在「丢一个、补一个」时静默通过。
 *
 * <p>五条判据，其中两条是反例（{@link #aProductMissingOneClassFailsAndNamesThePackageAndTheClass}、
 * {@link #anEntryThatCannotBeProjectedIsNamedInsteadOfSilentlyDropped}）：只有正例的闸门证明不了它在拒绝。
 */
class HostIndexPackageCoverageTest {

    private static final String OBF_NATIVE_IMAGE = "ehk";
    private static final String NATIVE_IMAGE = "net/minecraft/class_1011";
    private static final String OBF_POSE_STACK = "eij";
    private static final String POSE_STACK = "net/minecraft/class_4587";
    private static final String RENDER_SYSTEM = "com/mojang/blaze3d/systems/RenderSystem";
    private static final String SERIALIZATION = "com/mojang/serialization/Dynamic";
    private static final String DATAFIXERS = "com/mojang/datafixers/DataFixer";

    @Test
    void theLedgerCountsEveryPackageOnBothSidesAndNoClassIsMissing(@TempDir Path directory) throws IOException {
        Path source = sourceJar(directory);
        HostNameMappings naming = intermediary(directory);
        Path product = directory.resolve("out-index.jar");

        HostIndexJarBuilder.project(source, product, naming);

        Map<String, int[]> ledger = ledgerOf(product);
        assertEquals(
                List.of("com/mojang/blaze3d/systems", "com/mojang/datafixers", "com/mojang/serialization", "net/minecraft"),
                List.copyOf(ledger.keySet()),
                "记账表要按包名升序逐包列全：漏一包就等于那一包没人看");
        assertEquals(1, ledger.get("com/mojang/blaze3d/systems")[0], "未混淆的 blaze3d 类留在 blaze3d 里（包是 systems 这一层）");
        assertEquals(1, ledger.get("com/mojang/blaze3d/systems")[1]);
        assertEquals(2, ledger.get("net/minecraft")[0], "被映射的两个类在源侧也记在它们**投影后**所在的包上");
        assertEquals(2, ledger.get("net/minecraft")[1]);
        for (Map.Entry<String, int[]> row : ledger.entrySet()) {
            assertEquals(
                    row.getValue()[0],
                    row.getValue()[1],
                    "包 " + row.getKey() + " 的源类数与产物类数必须相等：" + row.getValue()[0] + " vs " + row.getValue()[1]);
        }

        HostClassIndex index = HostClassIndex.ofJar(product);
        assertEquals(
                Set.of(
                        NATIVE_IMAGE.replace('/', '.'),
                        POSE_STACK.replace('/', '.'),
                        RENDER_SYSTEM.replace('/', '.'),
                        SERIALIZATION.replace('/', '.'),
                        DATAFIXERS.replace('/', '.')),
                index.classNames(),
                "被映射过的类以目标名在场，未混淆的类以原名在场——两种都必须在，不许只留一种");
        Map<String, String> provenance = provenanceOf(product);
        assertEquals("0", provenance.get("source.packages.short"), "差额为零也要印出来");
        assertEquals("5", provenance.get("source.classes"));
    }

    @Test
    void provenanceSourceClassesIsTheSourceJarsOwnClassEntryCount(@TempDir Path directory) throws IOException {
        Path source = sourceJar(directory);
        HostNameMappings naming = intermediary(directory);
        Path product = directory.resolve("out-index.jar");

        HostIndexJarBuilder.project(source, product, naming);

        int rawEntries = classEntryCount(source);
        Map<String, String> provenance = provenanceOf(product);
        assertEquals(5, rawEntries, "样本里就是五个类条目");
        assertEquals(
                Integer.toString(rawEntries),
                provenance.get("source.classes"),
                "source.classes 不许等于「我们收完的数」：它必须等于源 jar 自己的 .class 条目数");
        assertEquals(Integer.toString(rawEntries), provenance.get("source.class.entries.raw"));
        assertEquals("0", provenance.get("source.classes.excluded"));
        assertEquals("none", provenance.get("source.classes.excluded.names"));
    }

    @Test
    void aProductMissingOneClassFailsAndNamesThePackageAndTheClass(@TempDir Path directory) throws IOException {
        Path source = sourceJar(directory);
        HostNameMappings naming = intermediary(directory);
        Path product = directory.resolve("out-index.jar");
        HostIndexJarBuilder.project(source, product, naming);

        // 正例先立住：同一份产物、同一个入口，不少类时不抛。没有这一半，「它永远在抛」也能解释掉下面那条。
        HostIndexJarBuilder.verifyCoverage(source, product, naming);

        Path tampered = copyWithout(product, directory.resolve("tampered.jar"), NATIVE_IMAGE + ".class");
        IllegalStateException thrown = assertThrows(
                IllegalStateException.class,
                () -> HostIndexJarBuilder.verifyCoverage(source, tampered, naming),
                "产物少一个类必须失败：这条闸门的全部用途就是不让「收漏了」被读成「源里本来就没有」");
        String message = thrown.getMessage();
        assertTrue(
                message.startsWith(HostIndexJarBuilder.COVERAGE_GAP_CODE),
                "失败正文必须以码开头，报表才能按码聚合：" + message);
        assertTrue(message.contains("net/minecraft"), "要点名包：" + message);
        assertTrue(
                message.contains(OBF_NATIVE_IMAGE + " -> " + NATIVE_IMAGE),
                "要点名缺的类（源名与投影后的名字都给）：" + message);
        assertFalse(message.contains("com/mojang/blaze3d/systems"), "没缺的包不许进差额清单：" + message);
    }

    @Test
    void anEntryThatCannotBeProjectedIsNamedInsteadOfSilentlyDropped(@TempDir Path directory) throws IOException {
        Path source = jarWithExtraEntry(directory);
        HostNameMappings naming = intermediary(directory);
        Path product = directory.resolve("out-index.jar");

        HostIndexJarBuilder.project(source, product, naming);

        Map<String, String> provenance = provenanceOf(product);
        assertEquals("6", provenance.get("source.class.entries.raw"), "原始条目数包含收不进来的那一条");
        assertEquals("5", provenance.get("source.classes"), "它不进类表，所以 source.classes 要小一");
        assertEquals("1", provenance.get("source.classes.excluded"));
        String names = provenance.get("source.classes.excluded.names");
        assertTrue(
                names.contains("META-INF/versions/9/com/example/Extra.class"),
                "收不进来的条目必须留名——「少收了类」与「源里就没有这个类」在索引里长得一模一样：" + names);
    }

    @Test
    void packagesThatOnlyTheOverlayBringsInAreNotCountedAsSourceGaps(@TempDir Path directory) throws IOException {
        Path source = sourceJar(directory);
        HostNameMappings naming = intermediary(directory);
        Path overlay = jarOf(directory.resolve("overlay.jar"), Map.of("com/example/Extra", classBytes("com/example/Extra")));
        Path product = directory.resolve("out-index.jar");

        HostIndexJarBuilder.project(source, product, naming, List.of(overlay));

        Map<String, int[]> ledger = ledgerOf(product);
        assertTrue(ledger.containsKey("com/example"), "overlay 带来的包也要有一行，否则读者看不出它是补进来的：" + ledger.keySet());
        assertEquals(0, ledger.get("com/example")[0], "源侧没有这个包，记 0 而不是不写");
        assertEquals(1, ledger.get("com/example")[1]);
        assertEquals("0", provenanceOf(product).get("source.packages.short"));
    }

    /** 真实形态的样本：两个混淆类（intermediary 里换了包与名）、一个未混淆的 blaze3d 类、两个库包里的类。 */
    private static Path sourceJar(Path directory) throws IOException {
        Map<String, byte[]> classes = new LinkedHashMap<>();
        classes.put(OBF_NATIVE_IMAGE, classBytes(OBF_NATIVE_IMAGE));
        classes.put(OBF_POSE_STACK, classBytes(OBF_POSE_STACK));
        classes.put(RENDER_SYSTEM, classBytes(RENDER_SYSTEM));
        classes.put(SERIALIZATION, classBytes(SERIALIZATION));
        classes.put(DATAFIXERS, classBytes(DATAFIXERS));
        return jarOf(directory.resolve("client.jar"), classes);
    }

    /** 多一条 {@code META-INF/versions/9/...}：规范允许的排除，但必须能被读到，不许静默消失。 */
    private static Path jarWithExtraEntry(Path directory) throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put(OBF_NATIVE_IMAGE, classBytes(OBF_NATIVE_IMAGE));
        entries.put(OBF_POSE_STACK, classBytes(OBF_POSE_STACK));
        entries.put(RENDER_SYSTEM, classBytes(RENDER_SYSTEM));
        entries.put(SERIALIZATION, classBytes(SERIALIZATION));
        entries.put(DATAFIXERS, classBytes(DATAFIXERS));
        Path jar = jarOf(directory.resolve("client-with-metadata.jar"), entries);
        appendEntry(jar, "META-INF/versions/9/com/example/Extra.class", classBytes("com/example/Extra"));
        return jar;
    }

    private static HostNameMappings intermediary(Path directory) throws IOException {
        Path tiny = directory.resolve("mappings.tiny");
        Files.writeString(
                tiny,
                String.join(
                        "\n",
                        "tiny\t2\t0\tofficial\tintermediary",
                        "c\t" + OBF_NATIVE_IMAGE + "\t" + NATIVE_IMAGE,
                        "c\t" + OBF_POSE_STACK + "\t" + POSE_STACK,
                        ""),
                StandardCharsets.UTF_8);
        return HostNameMappings.fromTinyV2("intermediary", tiny);
    }

    /** 读记账表：{@code 包 -> [源类数, 产物类数]}，跳过表头注释。 */
    private static Map<String, int[]> ledgerOf(Path product) throws IOException {
        Map<String, int[]> rows = new TreeMap<>();
        List<String> lines = new ArrayList<>();
        try (ZipFile zip = new ZipFile(product.toFile())) {
            ZipEntry entry = zip.getEntry(HostIndexJarBuilder.PACKAGE_LEDGER_ENTRY);
            assertTrue(entry != null, "产物里必须有逐包记账表: " + HostIndexJarBuilder.PACKAGE_LEDGER_ENTRY);
            try (InputStream input = zip.getInputStream(entry)) {
                lines.addAll(new String(input.readAllBytes(), StandardCharsets.UTF_8).lines().toList());
            }
        }
        for (String line : lines) {
            if (line.isBlank() || line.startsWith("#")) {
                continue;
            }
            String[] cells = line.split("\t", -1);
            assertEquals(3, cells.length, "记账表每行三格（包 / 源 / 产物）：" + line);
            rows.put(cells[0], new int[] {Integer.parseInt(cells[1]), Integer.parseInt(cells[2])});
        }
        return rows;
    }

    private static Map<String, String> provenanceOf(Path product) throws IOException {
        return HostIndexProvenance.provenanceIfPresent(product).orElseThrow(() -> new AssertionError("产物没有 provenance"));
    }

    private static int classEntryCount(Path jar) throws IOException {
        int count = 0;
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            for (ZipEntry entry : Collections.list(zip.entries())) {
                if (!entry.isDirectory() && entry.getName().endsWith(".class")) {
                    count++;
                }
            }
        }
        return count;
    }

    /** 复制一份产物，去掉一个条目——用来把「少收了一个类」做成可执行的反例。 */
    private static Path copyWithout(Path source, Path target, String skipEntry) throws IOException {
        try (ZipFile zip = new ZipFile(source.toFile());
                ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(target))) {
            for (ZipEntry entry : Collections.list(zip.entries())) {
                if (entry.isDirectory() || entry.getName().equals(skipEntry)) {
                    continue;
                }
                out.putNextEntry(new ZipEntry(entry.getName()));
                try (InputStream input = zip.getInputStream(entry)) {
                    out.write(input.readAllBytes());
                }
                out.closeEntry();
            }
        }
        return target;
    }

    private static Path jarOf(Path jar, Map<String, byte[]> classes) throws IOException {
        try (OutputStream raw = Files.newOutputStream(jar); ZipOutputStream zip = new ZipOutputStream(raw)) {
            for (Map.Entry<String, byte[]> entry : classes.entrySet()) {
                zip.putNextEntry(new ZipEntry(entry.getKey() + ".class"));
                zip.write(entry.getValue());
                zip.closeEntry();
            }
        }
        return jar;
    }

    /** 往已存在的 jar 末尾追加一个条目。 */
    private static void appendEntry(Path jar, String entryName, byte[] bytes) throws IOException {
        Map<String, byte[]> all = new LinkedHashMap<>();
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            for (ZipEntry entry : Collections.list(zip.entries())) {
                try (InputStream input = zip.getInputStream(entry)) {
                    all.put(entry.getName(), input.readAllBytes());
                }
            }
        }
        all.put(entryName, bytes);
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(jar))) {
            for (Map.Entry<String, byte[]> entry : all.entrySet()) {
                out.putNextEntry(new ZipEntry(entry.getKey()));
                out.write(entry.getValue());
                out.closeEntry();
            }
        }
    }

    private static byte[] classBytes(String internalName) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, internalName, null, "java/lang/Object", null);
        writer.visitEnd();
        return writer.toByteArray();
    }
}
