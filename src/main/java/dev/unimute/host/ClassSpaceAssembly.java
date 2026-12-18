package dev.unimute.host;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * 「不许缺类」（CREW 23）的装载侧：把七类来源装配成一张 {@link ClassReferenceSweep.Snapshot}。
 *
 * <h2>为什么每个来源都要坐标 + 指纹</h2>
 *
 * <p>坐标回答「在哪」，指纹回答「是不是同一份」。只有坐标时，「同一个制品两次跑出两份清单」无法排除——
 * 而清单要进报告、要被人拿去复算，复算不了就等于没有。指纹进快照的 `snapshot=` 那条串，读报告的人
 * 可以拿它对同一份输入重跑一次，得到逐字相同的清单。
 *
 * <h2>来源与优先级的对应</h2>
 *
 * <pre>
 *   platform      ← 客户端 jar（{@code host-jar:<文件名>}）
 *   library       ← 版本 json 的库清单（每件一条 {@code library:<文件名>}）
 *   host-jar      ← 我们自己的宿主 jar（与 platform 同一个容器时只登记一次）
 *   shim          ← 上游包名前缀的垫片（{@code net/fabricmc/**} 等），从即将服务的类里按前缀切出
 *   host-injected ← 其余即将服务的类（宿主 + 注入产物）
 *   mod           ← 模组制品（{@code mod:<jar>}）
 *   nested        ← 模组里的嵌套层（{@code nested:<outer>!/<inner>}）
 * </pre>
 *
 * <h2>嵌套层为什么单列</h2>
 *
 * <p>`fabric-api` 一个制品就有 53 个嵌套模块。它们**不是缺件**：没挂载就是「我们没展开这一层」，
 * 是覆盖面问题。混进「缺类」会让读的人去补件，而真正要补的是展开逻辑。
 */
public final class ClassSpaceAssembly {

    /** 上游包名前缀：这些类由我们提供，缺了就是我们的债。 */
    private static final List<String> SHIM_PREFIXES =
            List.of("net/fabricmc/", "net/minecraftforge/", "org/spongepowered/", "org/apache/logging/");

    private ClassSpaceAssembly() {}

    /**
     * 装配一张快照。
     *
     * @param gameJar   客户端 jar（platform + host-jar 两档都指向它：它同时是「原版类」与「宿主字节」的来源）
     * @param libraries 版本 json 的库清单
     * @param served    即将服务的类（内部名 → 字节）：宿主 + 注入产物 + 模组
     * @param modJars   模组制品
     * @param nestedOnly 只出现在嵌套层里、本层没有直接展开的类（内部名 → 嵌层坐标）
     */
    public static ClassReferenceSweep.Snapshot snapshot(
            Path gameJar,
            List<Path> libraries,
            Map<String, byte[]> served,
            List<Path> modJars,
            Map<String, String> nestedOnly) {
        List<ClassReferenceSweep.SourceInput> inputs = new ArrayList<>();
        inputs.add(new ClassReferenceSweep.SourceInput(ClassReferenceSweep.Source.PLATFORM,
                "host-jar:" + gameJar.getFileName(), digestOf(gameJar), classNamesIn(gameJar)));
        for (Path library : libraries) {
            inputs.add(new ClassReferenceSweep.SourceInput(ClassReferenceSweep.Source.LIBRARY,
                    "library:" + library.getFileName(), digestOf(library), classNamesIn(library)));
        }
        Set<String> shimTypes = new TreeSet<>();
        Set<String> hostTypes = new TreeSet<>();
        for (String internal : served.keySet()) {
            if (isShim(internal)) {
                shimTypes.add(internal);
            } else {
                hostTypes.add(internal);
            }
        }
        inputs.add(new ClassReferenceSweep.SourceInput(ClassReferenceSweep.Source.SHIM,
                "shim:upstream-prefixes", digestOfNames(shimTypes), shimTypes));
        inputs.add(new ClassReferenceSweep.SourceInput(ClassReferenceSweep.Source.HOST_OR_INJECTED,
                "host-injected:" + hostTypes.size(), digestOfNames(hostTypes), hostTypes));
        for (Path modJar : modJars) {
            inputs.add(new ClassReferenceSweep.SourceInput(ClassReferenceSweep.Source.MOD,
                    "mod:" + modJar.getFileName(), digestOf(modJar), classNamesIn(modJar)));
        }
        Map<String, Set<String>> nested = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : nestedOnly.entrySet()) {
            nested.computeIfAbsent(entry.getValue(), ignored -> new TreeSet<>()).add(entry.getKey());
        }
        for (Map.Entry<String, Set<String>> layer : nested.entrySet()) {
            inputs.add(new ClassReferenceSweep.SourceInput(ClassReferenceSweep.Source.NESTED,
                    "nested:" + layer.getKey(), digestOfNames(layer.getValue()), layer.getValue()));
        }
        return ClassReferenceSweep.snapshotOf(inputs);
    }

    /** jar 里的类名（内部名）。读不出来就抛：那说明这个来源缺席了，「没读到」不许伪装成「里面没有」。 */
    public static Set<String> classNamesIn(Path jar) {
        Set<String> names = new TreeSet<>();
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            for (ZipEntry entry : Collections.list(zip.entries())) {
                String name = entry.getName();
                if (name.endsWith(".class") && !name.contains("!/")) {
                    names.add(name.substring(0, name.length() - ".class".length()));
                }
            }
        } catch (IOException unreadable) {
            throw new UncheckedIOException("类空间来源读不出来：" + jar.getFileName(), unreadable);
        }
        return names;
    }

    /** 文件内容指纹（SHA-256）：快照自证的一半。 */
    public static String digestOf(Path file) {
        try (InputStream in = Files.newInputStream(file)) {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[65536];
            int read;
            while ((read = in.read(buffer)) > 0) {
                digest.update(buffer, 0, read);
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (IOException | NoSuchAlgorithmException unreadable) {
            throw new IllegalStateException("来源指纹算不出来：" + file.getFileName(), unreadable);
        }
    }

    /** 内存里那批类的指纹：按名字排序后逐条喂名字，同一份集合必得同一个值。 */
    public static String digestOfNames(Set<String> names) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            for (String name : new TreeSet<>(names)) {
                digest.update(name.getBytes(StandardCharsets.UTF_8));
            }
            return "names:" + HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException missing) {
            throw new IllegalStateException("SHA-256 不可用", missing);
        }
    }

    private static boolean isShim(String internal) {
        for (String prefix : SHIM_PREFIXES) {
            if (internal.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }
}
