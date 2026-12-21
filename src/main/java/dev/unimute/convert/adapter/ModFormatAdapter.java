package dev.unimute.convert.adapter;

import dev.unimute.convert.LoaderClaims;
import dev.unimute.convert.SourceJar;
import dev.unimute.host.EntrypointArgumentProvider;
import dev.unimute.preflight.host.MappingProfile;
import dev.unimute.convert.TargetProjection;
import java.io.IOException;
import java.util.List;
import java.util.Set;

/**
 * 一种来源格式的**适配器**：把该格式的元数据与代码声明翻译成 UMIR。
 *
 * <p>这个接口是「格式」与「装配」之间唯一的交界。装配层（{@code host/LoaderPipeline}、
 * {@code convert/NestedModules}）只认三样东西：{@link LoaderClaims.Format}、{@link AdapterOutcome}、
 * {@link AdapterRegistry}。它不 import 任何一种格式的实现类，因此**摘掉任何一个单元**都只是少一个
 * 变体，装配层一个字都不用改。
 *
 * <h2>单元内的四件东西</h2>
 *
 * <ol>
 *   <li><b>入口</b>：{@link #convert(SourceJar)} —— 一个制品里每个模组一份 {@link AdapterOutcome}；</li>
 *   <li><b>能力声明</b>：{@link #entrypointArguments()} —— 本格式的入口点实参能提供哪些类型；</li>
 *   <li><b>拒绝码</b>：{@link #declaredCodes()} —— 只有本单元会产出的码（摘除这个单元，这些码就没有产出点）；</li>
 *   <li><b>元数据入口</b>：{@link #descriptorEntry()} —— 判定「这份制品是不是本格式」的条目名。</li>
 * </ol>
 *
 * <h2>实现约定</h2>
 *
 * <p>每个实现必须有一个 {@code public} 构造器 {@code (MappingProfile, TargetProjection)}：
 * {@link AdapterRegistry} 按类名反射构造它。这不是可选的约定，注册表找不到构造器就抛——
 * 「适配器写好了但装不上」必须在下一次装配时立刻暴露，不许变成一次静默跳过。
 *
 * <p><b>无状态</b>：同一个实例会被同一批里的每件制品复用。转换期可变状态一律留在
 * 调用栈里（{@code AdapterRegistry#convert} 不改适配器的字段）。
 */
public interface ModFormatAdapter {

    /** 本适配器负责的来源格式。 */
    LoaderClaims.Format format();

    /** 判定「这份制品是不是本格式」的元数据条目名（例如 {@code META-INF/mods.toml}）。 */
    String descriptorEntry();

    /**
     * 转换**这一层**：只读这份视图自己的元数据，制品里声明了几个模组就给几条结果（顺序按模组 id 排序）。
     *
     * <p>拒绝按制品产出（一条 {@link AdapterOutcome.Refused}），成功按模组产出。
     *
     * <p>「这一层」是刻意的边界：内嵌 jar 的展开由 {@link dev.unimute.convert.NestedModules} 负责
     * （一层、带配额与压缩比判据、逐层记账），两个地方各展一遍会让同一份内嵌模组被装两次。
     */
    List<AdapterOutcome> convert(SourceJar jar) throws IOException;

    /**
     * 转换**这一层连同它内嵌的模组**（装配层对整件制品用它）。
     *
     * <p>默认等于 {@link #convert(SourceJar)}：没有内嵌展开这一套的格式（Forge 的 {@code [[mods]]}
     * 是同层多声明，不是内嵌）不必实现它。Fabric / NeoForge 的 {@code META-INF/jars/} 与
     * {@code META-INF/jarjar/} 是真实的独立模组载荷，它们在各自单元里覆盖这个方法。
     */
    default List<AdapterOutcome> convertWithNested(SourceJar jar) throws IOException {
        return convert(jar);
    }

    /**
     * 入口点实参的能力声明：这一格式的模组入口点，宿主能提供哪些参数类型。
     *
     * <p>两条线（Forge / NeoForge）在 1.20.1 上参数**类型名相同**却可能供不供得出不同，所以这张表
     * 必须按线各答一份，不能共用一张。返回的实例同时供预检与运行期取参，两处读同一份声明。
     */
    EntrypointArgumentProvider entrypointArguments();

    /**
     * 只有本单元会产出的拒绝码（{@link dev.unimute.failure.Refusals} 里的常量值）。
     *
     * <p>它的唯一用途是让「摘掉这个单元会少掉哪些码」变成可测量的事实：摘除作业与记录表拿它对账，
     * 不再靠人回忆。所以它只许列**产出点在本单元里**的码——列多了会把别人的产出算成自己的，
     * 列少了会把真实的损失藏起来。
     */
    Set<String> declaredCodes();

    /**
     * 这一件制品的格式特定证据行（进启动摘要与记录表）。
     *
     * <p>默认没有：证据行不是每个格式都有。有的那条（Forge 线身份分不清）必须由**产出它的单元**给，
     * 不许写回装配层的 {@code if (format == …)}。
     *
     * @param jar    这一件制品（可能是内嵌层）
     * @param chosen 本次的来源判定（只读，不改判定）
     * @param origin 这一层的来源标识：外层制品名，或 {@code 外层!/内层路径}
     */
    default List<String> evidenceNotes(SourceJar jar, LoaderClaims.Chosen chosen, String origin)
            throws IOException {
        return List.of();
    }
}
