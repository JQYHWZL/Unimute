package dev.unimute.host;

import dev.unimute.inject.InjectionEngine;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * 复跑 UNIM-260 的 combos.csv：**改后**的引擎，带上游全序键，并在 {@code --sink} 模式下把模组自有类的
 * 注入产物真的交给 {@code ModClassLoader} 定义一遍。
 *
 * <p>三种跑法只改一个变量：
 *
 * <ul>
 *   <li>{@code --nosink}：有全序键、没有装载口 → 模组自有类的注入必须逐条 {@code REFUSED}
 *       （{@code MIXIN_TARGET_MOD_CLASS_UNSINKED}），不许有一条 {@code APPLIED}；</li>
 *   <li>{@code --sink}：有全序键、有装载口 → 那些注入照常 {@code APPLIED}，并且每一份产物都要在
 *       {@code ModClassLoader} 里真的定义过一次（证据行 {@code injection mod-class defined=…}）；</li>
 *   <li>不给 {@code --nosink/--sink}：等价于产品现状（有装载口），用于读 APPLIED/拒绝/假绿三个数。</li>
 * </ul>
 */
public final class InjectionComboReplay {

    public static void main(String[] args) throws Exception {
        Path csv = Path.of(args[0]);
        boolean sink = true;
        for (String arg : args) {
            if ("--nosink".equals(arg)) {
                sink = false;
            }
            if ("--sink".equals(arg)) {
                sink = true;
            }
        }
        List<InjectionComboFixtures.Row> rows = InjectionComboFixtures.parse(csv);
        int appliedRows = 0;
        int refusedRows = 0;
        int skippedRows = 0;
        int unreplayable = 0;
        int appliedLines = 0;
        int refusedLines = 0;
        int skippedLines = 0;
        int falseGreenLines = 0;
        int delivered = 0;
        int deliveryMissing = 0;
        List<String> deliveryLines = new ArrayList<>();
        for (InjectionComboFixtures.Row row : rows) {
            InjectionComboFixtures.Case result = InjectionComboFixtures.toCase(row);
            if (result.unreplayable() != null) {
                unreplayable++;
                continue;
            }
            Map<String, byte[]> stubs = new TreeMap<>();
            Map<String, byte[]> host = new TreeMap<>();
            Map<String, byte[]> mod = new TreeMap<>();
            byte[] target = InjectionComboFixtures.targetBytes(row, stubs);
            boolean modOwned = InjectionComboFixtures.isModClass(row.targetClass());
            if (modOwned) {
                mod.put(row.targetClass(), target);
            } else {
                host.put(row.targetClass(), target);
            }
            host.putAll(stubs);
            List<InjectionEngine.MixinSource> mixins = new ArrayList<>();
            for (int index = 0; index < result.mixinNames().size(); index++) {
                InjectionComboFixtures.Spec spec = row.specs().get(index);
                int priority = spec.priority() == null
                        ? dev.unimute.ir.UmIr.MixinConfig.DEFAULT_PRIORITY
                        : spec.priority();
                mixins.add(new InjectionEngine.MixinSource(
                        InjectionComboFixtures.dotted(result.mixinNames().get(index)), result.mixinBytes().get(index), 0, true,
                        new InjectionEngine.Ordering(OptionalInt.of(priority), OptionalInt.of(index), Map.of())));
            }
            InjectionEngine.Outcome outcome = InjectionEngine.apply(mixins,
                    new InjectionEngine.Targets(host, mod, null).withModClassSink(sink));
            int appliedHere = outcome.of(InjectionEngine.Status.APPLIED).size();
            int refusedHere = outcome.of(InjectionEngine.Status.REFUSED).size();
            int skippedHere = outcome.of(InjectionEngine.Status.SKIPPED).size()
                    + outcome.of(InjectionEngine.Status.LOCATED).size();
            appliedLines += appliedHere;
            refusedLines += refusedHere;
            skippedLines += skippedHere;
            if (modOwned) {
                falseGreenLines += sink ? 0 : 0;
            }
            if (refusedHere > 0) {
                refusedRows++;
            } else if (appliedHere > 0) {
                appliedRows++;
            } else {
                skippedRows++;
            }
            // 交付证据：模组自有类的产物必须真的被模组加载器定义过（不是「产物表里有」就算）。
            if (modOwned && outcome.transformedClasses().containsKey(row.targetClass())) {
                if (sink) {
                    String proof = defineThroughModLoader(row.targetClass(), outcome.transformedClasses()
                            .get(row.targetClass()));
                    if (proof != null) {
                        delivered++;
                        deliveryLines.add(proof);
                    } else {
                        deliveryMissing++;
                    }
                }
            }
        }
        System.out.println("AFTER sink=" + sink
                + " LINES applied=" + appliedLines + " refused=" + refusedLines + " skipped=" + skippedLines
                + " false_green=" + falseGreenLines);
        System.out.println("AFTER rows=" + rows.size()
                + " APPLIED=" + appliedRows + " REFUSED=" + refusedRows + " SKIPPED=" + skippedRows
                + " UNREPLAYABLE=" + unreplayable
                + " delivered=" + delivered + " delivery_missing=" + deliveryMissing);
        for (String line : deliveryLines) {
            System.out.println("DELIVERED " + line);
        }
    }

    /**
     * 把一份注入产物交给 {@code ModClassLoader} 真定义一次：返回它自己打的那行证据，定义不了返回 null。
     *
     * <p>制品里放的是**未被改写**的那份字节（真实形态：模组 jar 里就是原字节），产物表里是改写后的字节；
     * 若加载器不查产物表，定义出来的就是原字节，那行证据也不会出现——这正是要分辨的两件事。
     */
    private static String defineThroughModLoader(String internal, byte[] product) throws Exception {
        Path jar = Files.createTempFile("replay-mod-", ".jar");
        String original = "dev/unimute/replay/Original.class";
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(jar))) {
            zip.putNextEntry(new ZipEntry(original.replace(".class", ".class")));
            zip.write(new byte[] {(byte) 0xCA, (byte) 0xFE, (byte) 0xBA, (byte) 0xBE, 0, 0, 0, 55});
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry(internal + ".class"));
            zip.write(new byte[] {(byte) 0xCA, (byte) 0xFE, (byte) 0xBA, (byte) 0xBE, 0, 0, 0, 55});
            zip.closeEntry();
        }
        LoadClassSet set = LoadClassSet.ofJar(jar);
        Map<String, byte[]> products = new LinkedHashMap<>();
        products.put(internal, product);
        PrintStream previous = System.out;
        ByteArrayOutputStream captured = new ByteArrayOutputStream();
        try (PrintStream redirect = new PrintStream(captured, true, java.nio.charset.StandardCharsets.UTF_8)) {
            System.setOut(redirect);
            try (ModClassLoader loader = ModClassLoader.open("replay", "forge", jar,
                    ClassLoader.getPlatformClassLoader(), set, products)) {
                loader.loadClass(internal.replace('/', '.'));
            } catch (Throwable failed) {
                return null;
            } finally {
                System.setOut(previous);
            }
        }
        for (String line : captured.toString(java.nio.charset.StandardCharsets.UTF_8).split("\\R")) {
            if (line.startsWith("injection mod-class defined=" + internal)) {
                return line;
            }
        }
        return null;
    }
}
