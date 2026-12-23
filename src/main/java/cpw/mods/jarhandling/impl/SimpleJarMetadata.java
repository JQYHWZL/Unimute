package cpw.mods.jarhandling.impl;

import cpw.mods.jarhandling.JarMetadata;
import cpw.mods.jarhandling.SecureJar;
import java.util.List;
import java.util.Set;

/**
 * 上游 {@code cpw.mods:securejarhandler:2.1.10}（sha256=7ec9207f47bc8847a16566b9a3b4ced8d073c49592897eb30ce2aaf643fdfcab）里的公开 record。
 *
 * <p>upstream: cpw.mods.jarhandling.impl.SimpleJarMetadata（securejarhandler 2.1.10）——
 * record {@code (String name, String version, Set<String> pkgs, List<SecureJar$Provider> providers)}
 * implements {@code JarMetadata}；{@code descriptor()} 按名字、版本、包列表与提供者现场拼一个
 * {@code ModuleDescriptor}。
 *
 * <p>本类<b>手写</b>：record 型（生成器不还原 record 分量、也不会写 record 的规范构造器）。
 *
 * <p>已实现：四个分量与访问器 {@code name()} / {@code version()} / {@code pkgs()} / {@code providers()}
 * （javac 生成，与上游形态一致）。
 * 未实现：{@code descriptor()} —— 抛 {@code UnsupportedOperationException}（码
 * {@code SHIM_MEMBER_UNIMPLEMENTED}）。上游要按包名与提供者拼 {@code ModuleDescriptor}，还有一条
 * "自动模块名清洗"路径；拼错的描述符会让 {@code ModuleLayer} 把模组放进错的模块里。
 */
public record SimpleJarMetadata(String name, String version, Set<String> pkgs,
        List<SecureJar.Provider> providers) implements JarMetadata {

    @Override
    public java.lang.module.ModuleDescriptor descriptor() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 本成员语义未实现 cpw.mods.jarhandling.impl.SimpleJarMetadata#descriptor()Ljava/lang/module/ModuleDescriptor;");
    }
}
