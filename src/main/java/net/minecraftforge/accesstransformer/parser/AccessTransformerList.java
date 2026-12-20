package net.minecraftforge.accesstransformer.parser;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraftforge.accesstransformer.AccessTransformer;
import net.minecraftforge.accesstransformer.INameHandler;
import org.objectweb.asm.Type;

/**
 * 上游 Forge 47.4.28 的 {@code net.minecraftforge.accesstransformer.parser.AccessTransformerList}：
 * 「一份 AT 文件解析出来的规则表」。
 *
 * <h2>语料证据</h2>
 *
 * <p>{@code AccessTransformerList."<init>"()} 被真实调用（{@code Methodref}）。
 *
 * <h2>对齐情况（基线 MEMBER 行）</h2>
 *
 * <pre>
 * M <init>()  M containsClassTarget(Type)Z  M getAccessTransformers()Map
 * M getTransformersForTarget(Type)Map  M loadFromPath(Path, String)  M loadFromResource(String)  M setNameHandler(INameHandler)
 * </pre>
 *
 * <p><b>实现了</b>：构造器与三个查询（{@code containsClassTarget}、{@code getAccessTransformers}、
 * {@code getTransformersForTarget}）与 {@code setNameHandler}——都是真表查询。
 *
 * <p><b>没实现</b>：{@code loadFromPath} / {@code loadFromResource}。解析 AT 文本的实现在本仓
 * {@code dev.unimute.host.AccessTransformers}（它同时负责跨来源合并与拒绝记账）；这里声明一个「读完了」
 * 的空方法会让调用方以为规则已经进来了。**不声明** = 调用即 {@code NoSuchMethodError}，响亮。
 */
public class AccessTransformerList {

    private final Map<Type, Map<String, AccessTransformer>> transformers = new LinkedHashMap<>();

    private INameHandler nameHandler;

    public AccessTransformerList() {
    }

    public void setNameHandler(INameHandler handler) {
        this.nameHandler = handler;
    }

    public INameHandler getNameHandler() {
        return nameHandler;
    }

    public Map<Type, Map<String, AccessTransformer>> getAccessTransformers() {
        Map<Type, Map<String, AccessTransformer>> copy = new LinkedHashMap<>();
        transformers.forEach((type, rules) -> copy.put(type, Map.copyOf(rules)));
        return Map.copyOf(copy);
    }

    public boolean containsClassTarget(Type classType) {
        return classType != null && transformers.containsKey(classType);
    }

    /** 上游：该类上的规则，键是「成员名 + 描述符」。没有规则时返回空表（上游同样如此）。 */
    public Map<String, AccessTransformer> getTransformersForTarget(Type classType) {
        return transformers.getOrDefault(classType, Map.of());
    }

    /** 供解析方登记一条已解析的规则（本仓的解析器从 {@code AccessTransformers} 侧调）。 */
    public void register(AccessTransformer transformer) {
        if (transformer == null) {
            throw new IllegalArgumentException("规则不得为空：空规则会让表里多一条什么都不做的项");
        }
        Type owner = transformer.getTarget().getASMType();
        String key = transformer.getTarget().targetName() + transformer.getTarget().getDescriptor();
        transformers.computeIfAbsent(owner, type -> new LinkedHashMap<>()).put(key, transformer);
    }
}
