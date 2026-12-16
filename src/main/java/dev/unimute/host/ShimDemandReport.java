package dev.unimute.host;

import dev.unimute.preflight.host.HostIndexJarBuilder;
import dev.unimute.preflight.host.ShimDemand;
import dev.unimute.preflight.MixinPreflight;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.Collection;
import java.util.Enumeration;
import java.util.List;
import java.util.TreeSet;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * 垫片面需求的**记录侧**：本次加载里被点名过的垫片类，落进预检那一栏的 {@code ShimDemand}。
 *
 * <p>为什么需要这一层：{@code ShimCoverage} 的分母是「需求面」，而需求只存在于解析那一刻——
 * 事后拿静态清单冒充「这一次真实制品要什么」是错的。过去 {@code ShimDemand} 在产品里**零消费**，
 * 于是那条刻度算得出、却没有任何数据可算。
 *
 * <p><b>现在只印「数还没法算」，不印覆盖率</b>：一份带 {@code SourceKind.SHIM} 的索引还没有搬进启动路径
 * （它现在只活在 L3 的离线工具 {@code HostIndexCoverageMain} 里）。没有那份索引时把
 * {@code ShimCoverage.absent()} 算出来，会把每一条需求都记成「索引里没有」，{@code cov} 恒为 0——
 * 读的人会以为「垫片面覆盖为零」。所以这一轮只写一行
 * {@code shim.demand.pending classes=<D> reason=index.has-no-shim-source}，明确说这是缺席而不是零覆盖。
 *
 * <p>{@code <D>} 与落进 {@link ShimDemand} 的逐条成员**是同一份数据的两个视图**：都来自
 * {@link #collect} 收的那一遍，不许一处数类、一处数成员。
 */
final class ShimDemandReport {

    /** 需求侧只有一条来源时用不到别的；这条常量写死是有意的，读日志的人按它分辨「缺席」与「零覆盖」。 */
    static final String PENDING_REASON = "index.has-no-shim-source";

    private ShimDemandReport() {
    }

    /**
     * 收集本次加载点名的垫片类与成员。
     *
     * <p>去重由 {@link ShimDemand} 自己做（键是类名、值是成员集合）：同一个类被两件制品点名只留一份，
     * 同一个成员被要两次只留一份。所以 {@code demandedClasses()} 就是「distinct 垫片类数」。
     */
    static ShimDemand collect(List<MixinPreflight.SlotClaim> claims) {
        ShimDemand demand = new ShimDemand();
        for (MixinPreflight.SlotClaim claim : claims) {
            String target = claim.targetClass();
            if (HostIndexJarBuilder.isShimPackage(target)) {
                demand.requestedMember(target, claim.member());
            }
        }
        return demand;
    }

    /**
     * 需求面收全：{@code SlotClaim}（注入目标）<b>加上</b>每件制品类文件里的全部类引用
     * （父类/接口/描述符/签名/注解/指令 owner/类常量，与 {@link ModByteResidueGate} 同一次扫描）。
     *
     * <p>v1 只收 {@code SlotClaim}，于是「字段类型里写了一个垫片类」「父类是垫片类」这类引用在需求面上看不见——
     * 漏检的根就在这里。现在两路并集，注入目标只是其中一类证据，不是全部。
     *
     * <p>读不开的制品（zip 坏、输入流断）不静默跳过：规划阶段已经读过同一只 jar，走到这里再失败说明
     * 文件状态变了，带路径抛 {@link IllegalStateException}，不让需求面悄悄少一截。
     */
    static ShimDemand collect(List<MixinPreflight.SlotClaim> claims, List<Path> modJars) {
        ShimDemand demand = collect(claims);
        for (Path jar : modJars) {
            collectJarReferences(jar, demand);
        }
        return demand;
    }

    private static void collectJarReferences(Path jar, ShimDemand demand) {
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                String entryName = entry.getName();
                if (!entryName.endsWith(".class") || entryName.startsWith("META-INF/")) {
                    continue;
                }
                byte[] bytes;
                try (InputStream in = zip.getInputStream(entry)) {
                    bytes = in.readAllBytes();
                }
                for (String referenced : ModByteResidueGate.referencedClasses(entryName, bytes)) {
                    if (HostIndexJarBuilder.isShimPackage(referenced)) {
                        demand.requestedClass(referenced.replace('/', '.'));
                    }
                }
            }
        } catch (IOException | RuntimeException unreadable) {
            // 不吞：规划阶段已经用 ZipFile 读过同一只 jar，这里再读不开说明状态变了（文件被换/被删）。
            // 静默跳过会让需求面悄悄少一截，正是本类要堵的那类漏洞，故带 jar 路径抛出。
            throw new IllegalStateException("模组制品读不出来（需求面收集）：" + jar + " → " + unreadable, unreadable);
        }
    }

    /**
     * 本次点名、但本加载器**确实取不到字节**的垫片类（升序点名）。
     *
     * <p>判据是运行期真正供字节的那一处（{@link HostClassLoader#shimBytes}），不是索引里的声明：
     * 索引说「我们是垫片」而字节取不到时，模组拿到的是 {@code HOST_CLASS_ABSENT}，那就是缺口。
     * 行尾的 {@code reason=shim-bytes-absent} 与 {@code pendingLine} 的 {@code reason=} 同一格式。
     */
    static String missingLine(ShimDemand demand) {
        TreeSet<String> missing = new TreeSet<>();
        for (String name : demand.snapshot().keySet()) {
            if (HostClassLoader.shimBytes(name.replace('.', '/')).isEmpty()) {
                missing.add(name);
            }
        }
        return "shim.demand.missing classes=" + missing.size()
                + " names=" + (missing.isEmpty() ? "[]" : String.join(",", missing))
                + " reason=shim-bytes-absent";
    }

    /** 一个都没点名时也要有对象可印（{@code <D>=0} 是真值，不是「没算」）。 */
    static ShimDemand collect(Collection<String> demandedClasses) {
        ShimDemand demand = new ShimDemand();
        for (String target : new TreeSet<>(demandedClasses)) {
            if (HostIndexJarBuilder.isShimPackage(target)) {
                demand.requestedClass(target);
            }
        }
        return demand;
    }

    /**
     * 启动摘要那一行。**不许出现 {@code cov}**：没有带 SHIM 源的索引时那个比值恒为 0，
     * 印出来就是把「我们没问」读成「一条都没覆盖」。
     */
    static String pendingLine(ShimDemand demand) {
        return "shim.demand.pending classes=" + demand.demandedClasses() + " reason=" + PENDING_REASON;
    }
}
