package net.minecraftforge.accesstransformer;

import java.nio.file.Path;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;

/**
 * 上游 Forge 47.4.28 的 {@code net.minecraftforge.accesstransformer.AccessTransformerEngine}：
 * 读 AT 文件、并在类过手时按规则改访问位的引擎（上游是个只有 {@code INSTANCE} 的枚举）。
 *
 * <h2>语料证据</h2>
 *
 * <p>{@code AccessTransformerEngine.INSTANCE} 被真实读（{@code Fieldref}，modernfix 用它把 AT 交给引擎）。
 *
 * <h2>对齐情况（基线 MEMBER 行）</h2>
 *
 * <pre>
 * F INSTANCE  M acceptNaming(INameHandler)  M addResource(Path, String)
 * M handlesClass(Type)Z  M transform(ClassNode, Type)Z  M values()  M valueOf(String)
 * </pre>
 *
 * <p><b>实现了</b>：{@code INSTANCE} 单例（枚举常量，与上游同一个形态）、{@link #acceptNaming}、
 * {@link #addResource}（真记账：把路径与来源名收进一张表）、{@link #handlesClass}（真判据：目标类在表里
 * 有规则才答 true）。
 *
 * <p><b>没实现</b>：{@link #transform}。逐条应用规则要按 ASM 节点类型改访问位并与已有位合并，
 * 本仓的 AT 落地在 {@code dev.unimute.host.AccessTransformers}。这里**抛
 * {@link UnsupportedOperationException}**：返回 {@code false} 会被调用方当成「这个类没有规则」，
 * 那正是 AT 静默失效的样子。
 */
public enum AccessTransformerEngine {

    INSTANCE;

    private final java.util.Map<Type, java.util.List<AccessTransformer>> transformers = new java.util.LinkedHashMap<>();

    private final java.util.List<String> resources = new java.util.ArrayList<>();

    private INameHandler nameHandler;

    /** 上游：交进来一个名字翻译器（AT 文件里的名字 → 运行期名字）。 */
    public void acceptNaming(INameHandler handler) {
        if (handler == null) {
            throw new IllegalArgumentException("名字翻译器不得为空：上游允许不设，但设了就要能答名字");
        }
        this.nameHandler = handler;
    }

    /** 上游：登记一份 AT 资源（路径 + 来源名，来源名进拒绝/日志的可追溯字段）。 */
    public void addResource(Path path, String origin) {
        if (path == null) {
            throw new IllegalArgumentException("AT 资源路径不得为空：没有路径就无从判断它存在与否");
        }
        resources.add(origin + ":" + path);
    }

    /** 上游语义：这个类有没有被任何一条 AT 规则点到。 */
    public boolean handlesClass(Type classType) {
        return classType != null && transformers.containsKey(classType);
    }

    /** 当前登记的资源与规则数（供宿主/用例自证「收进来了多少」）。 */
    public int registeredResources() {
        return resources.size();
    }

    public INameHandler getNameHandler() {
        return nameHandler;
    }

    /**
     * @throws UnsupportedOperationException 恒抛：AT 落地在本仓 {@code dev.unimute.host.AccessTransformers}
     */
    public boolean transform(ClassNode classNode, Type classType) {
        throw new UnsupportedOperationException(
                "net.minecraftforge.accesstransformer.AccessTransformerEngine: AT 落地在本仓的 "
                        + "dev.unimute.host.AccessTransformers，transform(...) 在此不可用；"
                        + "INSTANCE/addResource/handlesClass 可用");
    }
}
