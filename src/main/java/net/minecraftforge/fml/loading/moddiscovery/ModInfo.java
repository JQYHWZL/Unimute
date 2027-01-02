package net.minecraftforge.fml.loading.moddiscovery;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraftforge.forgespi.language.IConfigurable;
import org.apache.maven.artifact.versioning.ArtifactVersion;
import org.apache.maven.artifact.versioning.DefaultArtifactVersion;

/**
 * 上游 Forge 47.4.28 的 {@code net.minecraftforge.fml.loading.moddiscovery.ModInfo}：
 * 一个模组的元数据（id / 名字 / 版本 / 描述 / 依赖…），来源是它自己那份 {@code mods.toml} 里的 {@code [[mods]]}。
 *
 * <h2>基准与参考（借鉴，不是移植）</h2>
 *
 * <p>参考实现：{@code MinecraftForge/MinecraftForge} 的 {@code 1.20.x} 分支
 * {@code src/main/java/net/minecraftforge/fml/loading/moddiscovery/ModInfo.java}。
 * 行为是**按 key 从 {@link IConfigurable} 里取值**：{@code modId}（必填）、{@code displayName}（缺省＝modId）、
 * {@code description}、{@code version}（解析成 {@link ArtifactVersion}）、{@code namespace}（缺省＝mod id）。
 *
 * <h2>实现了什么</h2>
 *
 * <p>{@link #getConfig()}、{@link #getConfigElement(String[])}、{@link #getConfigList(String[])}、
 * {@link #getModId()}、{@link #getDisplayName()}、{@link #getDescription()}、{@link #getVersion()}、
 * {@link #getNamespace()}、{@link #getOwningFile()}。取值缺省按上游：{@code modId} 没有就抛（没有它这一条不是模组），
 * {@code displayName} 缺省取 modId，{@code description} 缺省为空串，{@code namespace} 缺省取 modId。
 *
 * <p>上游<b>没有</b> {@code toString()} 覆写（{@code javap -p} 全文无该成员），本类同样不声明：隐式调用面
 * 直接落 {@code Object#toString()}。此前这里有一条 {@code return getModId();}——缺 {@code modId} 时抛
 * {@code IllegalStateException}，而 {@code toString()} 会被日志与调试器隐式调用，打印一行元数据就能把加载炸掉；
 * 它也不是上游的形态，所以删掉而不是换个返回文本（补一个上游没有的成员，等于我们自己发明一个公开面）。
 *
 * <p><b>没实现</b>（上游有、这里抛 {@link UnsupportedOperationException} 并点名）：
 * {@code getDependencies()}、{@code getForgeFeatures()}、{@code getModProperties()}、{@code getLogoFile()}、
 * {@code getLogoBlur()}、{@code getUpdateURL()}、{@code getModURL()}。这些要把 {@code mods.toml} 的嵌套表
 * （{@code [[dependencies.x]]}、{@code logoFile}、{@code modproperties}）解析成结构体，本仓**没有那份 TOML 语义**；
 * 返回空列表/空 Map 会被上层读成「这个模组没有任何依赖」——那正是误判成「模组缺陷」的来源。
 */
public class ModInfo implements net.minecraftforge.forgespi.language.IModInfo {

    /** 所属制品信息：文件信息建好之后挂上（装载台账那一份 {@code ModInfo} 就是这样来的）。 */
    private ModFileInfo owningFile;

    private final IConfigurable config;

    public ModInfo(ModFileInfo owningFile, IConfigurable config) {
        if (config == null) {
            throw new IllegalArgumentException("配置不得为空：没有它这一条元数据无从取值");
        }
        this.owningFile = owningFile;
        this.config = config;
    }

    /**
     * 先建元数据、后挂制品信息：装载台账先按 {@code modId} 建这一条，再由 {@code ModFileInfo}
     * 那一侧把同一个对象挂到所属文件上。上游的 {@code ModInfo} 也是在 {@code ModFileInfo} 里构造的，
     * 两者必须互相指到同一个对象（模组拿 {@code getOwningFile().getMods()} 会按身份比较）。
     */
    public ModInfo(IConfigurable config) {
        this(null, config);
    }

    /** 挂上所属制品信息（只挂一次；第二次挂说明有人建了第二份对象，两份元数据会各说一套）。 */
    public void attachOwningFile(ModFileInfo file) {
        if (owningFile != null) {
            throw new IllegalStateException("ModInfo 的 owningFile 已经挂过了（模组 " + getModId() + "）：不覆盖");
        }
        this.owningFile = java.util.Objects.requireNonNull(file, "file");
    }

    public IConfigurable getConfig() {
        return config;
    }

    public Optional<Object> getConfigElement(String... path) {
        return config.getConfigElement(path);
    }

    public List<Object> getConfigList(String... path) {
        return config.getConfigList(path);
    }

    /** 上游：模组 id（必填——缺了它这一条不是模组）。 */
    public String getModId() {
        return getConfigElement("modId").map(String::valueOf)
                .orElseThrow(() -> new IllegalStateException("mods.toml 的 [[mods]] 段缺 modId：这一条不能当模组"));
    }

    /** 上游：显示名，缺省取 mod id。 */
    public String getDisplayName() {
        return getConfigElement("displayName").map(String::valueOf).orElseGet(this::getModId);
    }

    /** 上游：描述，缺省空串（上游对「没写描述」就是空串，不是 null）。 */
    public String getDescription() {
        return getConfigElement("description").map(String::valueOf).orElse("");
    }

    /** 上游：版本，解析成 {@link ArtifactVersion}；解析不了按原版字符串兜底。 */
    public ArtifactVersion getVersion() {
        String raw = getConfigElement("version").map(String::valueOf).orElseThrow(
                () -> new IllegalStateException("mods.toml 的 [[mods]] 段缺 version：" + getModId()));
        return new DefaultArtifactVersion(raw);
    }

    /** 上游：命名空间，缺省取 mod id（模组自己的资源命名空间）。 */
    public String getNamespace() {
        return getConfigElement("namespace").map(String::valueOf).orElseGet(this::getModId);
    }

    public ModFileInfo getOwningFile() {
        return owningFile;
    }

    /**
     * @throws UnsupportedOperationException 恒抛：本仓不解析 {@code [[dependencies.*]]}（见类注释）
     */
    public List<? extends net.minecraftforge.forgespi.language.IModInfo.ModVersion> getDependencies() {
        throw unsupported("getDependencies");
    }

    /**
     * @throws UnsupportedOperationException 恒抛：本仓不解析 {@code forgefeatures}（见类注释）
     */
    public List<?> getForgeFeatures() {
        throw unsupported("getForgeFeatures");
    }

    /**
     * @throws UnsupportedOperationException 恒抛：本仓不解析 {@code modproperties}（见类注释）
     */
    public Map<String, Object> getModProperties() {
        throw unsupported("getModProperties");
    }

    /**
     * @throws UnsupportedOperationException 恒抛：本仓不解析 {@code logoFile}（见类注释）
     */
    public Optional<String> getLogoFile() {
        throw unsupported("getLogoFile");
    }

    /**
     * @throws UnsupportedOperationException 恒抛：本仓不解析 {@code logoBlur}（见类注释）
     */
    public boolean getLogoBlur() {
        throw unsupported("getLogoBlur");
    }

    /**
     * @throws UnsupportedOperationException 恒抛：本仓不解析 {@code updateJSONURL}（见类注释）
     */
    public Optional<java.net.URL> getUpdateURL() {
        throw unsupported("getUpdateURL");
    }

    /**
     * @throws UnsupportedOperationException 恒抛：本仓不解析 {@code modUrl}（见类注释）
     */
    public Optional<java.net.URL> getModURL() {
        throw unsupported("getModURL");
    }

    private static UnsupportedOperationException unsupported(String member) {
        return new UnsupportedOperationException(
                "net.minecraftforge.fml.loading.moddiscovery.ModInfo#" + member + ": 本仓不解析 mods.toml 的嵌套表，"
                        + "返回空列表/空 Map 会被上层读成「没有依赖」这类结论");
    }

    /**
     * 上游 {@code ModInfo.ModVersion}：{@code mods.toml} 里一条 {@code [[dependencies.*]]} 声明。
     */
    class ModVersion implements net.minecraftforge.forgespi.language.IModInfo.ModVersion {
        private net.minecraftforge.forgespi.language.IModInfo owner;
        private final String modId;
        private final org.apache.maven.artifact.versioning.VersionRange versionRange;
        private final boolean mandatory;
        private final net.minecraftforge.forgespi.language.IModInfo.Ordering ordering;
        private final net.minecraftforge.forgespi.language.IModInfo.DependencySide side;
        private final Optional<java.net.URL> referralUrl;

        public ModVersion(net.minecraftforge.forgespi.language.IModInfo owner, IConfigurable config) {
            this.owner = owner;
            this.modId = (String) config.getConfigElement("modId").orElseThrow(
                    () -> new InvalidModFileException("Missing required field modid in dependency",
                            owner.getOwningFile()));
            this.mandatory = (Boolean) config.getConfigElement("mandatory").orElseThrow(
                    () -> new InvalidModFileException("Missing required field mandatory in dependency",
                            owner.getOwningFile()));
            this.versionRange = config.getConfigElement("versionRange")
                    .map(v -> {
                        try {
                            return org.apache.maven.artifact.versioning.VersionRange.createFromVersionSpec((String) v);
                        } catch (org.apache.maven.artifact.versioning.InvalidVersionSpecificationException e) {
                            throw new IllegalArgumentException(e);
                        }
                    })
                    .orElse(net.minecraftforge.forgespi.language.IModInfo.UNBOUNDED);
            this.ordering = config.getConfigElement("ordering")
                    .map(v -> net.minecraftforge.forgespi.language.IModInfo.Ordering.valueOf((String) v))
                    .orElse(net.minecraftforge.forgespi.language.IModInfo.Ordering.NONE);
            this.side = config.getConfigElement("side")
                    .map(v -> net.minecraftforge.forgespi.language.IModInfo.DependencySide.valueOf((String) v))
                    .orElse(net.minecraftforge.forgespi.language.IModInfo.DependencySide.BOTH);
            this.referralUrl = config.getConfigElement("referralUrl")
                    .map(v -> net.minecraftforge.fml.loading.StringUtils.toURL((String) v));
        }

        public String getModId() {
            return this.modId;
        }

        public org.apache.maven.artifact.versioning.VersionRange getVersionRange() {
            return this.versionRange;
        }

        public boolean isMandatory() {
            return this.mandatory;
        }

        public net.minecraftforge.forgespi.language.IModInfo.Ordering getOrdering() {
            return this.ordering;
        }

        public net.minecraftforge.forgespi.language.IModInfo.DependencySide getSide() {
            return this.side;
        }

        public void setOwner(net.minecraftforge.forgespi.language.IModInfo owner) {
            this.owner = owner;
        }

        public net.minecraftforge.forgespi.language.IModInfo getOwner() {
            return this.owner;
        }

        public Optional<java.net.URL> getReferralURL() {
            return this.referralUrl;
        }
            // region forge1211gen net/minecraftforge/fml/loading/moddiscovery/ModInfo$ModVersion
        public boolean equals(java.lang.Object a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.moddiscovery.ModInfo.ModVersion#equals(Ljava/lang/Object;)Z");
        }
        public int hashCode() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.moddiscovery.ModInfo.ModVersion#hashCode()I");
        }
        public  static net.minecraftforge.fml.loading.moddiscovery.ModInfo.ModVersion of(net.minecraftforge.forgespi.language.IModInfo a0, net.minecraftforge.forgespi.language.IConfigurable a1) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.moddiscovery.ModInfo.ModVersion#of(Lnet/minecraftforge/forgespi/language/IModInfo;Lnet/minecraftforge/forgespi/language/IConfigurable;)Lnet/minecraftforge/fml/loading/moddiscovery/ModInfo$ModVersion;");
        }
        public net.minecraftforge.fml.loading.moddiscovery.ModInfo.Holder owner() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.moddiscovery.ModInfo.ModVersion#owner()Lnet/minecraftforge/fml/loading/moddiscovery/ModInfo$Holder;");
        }
        public java.lang.String toString() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.moddiscovery.ModInfo.ModVersion#toString()Ljava/lang/String;");
        }
        // endregion forge1211gen
    }
    // region forge1211gen net/minecraftforge/fml/loading/moddiscovery/ModInfo
    public ModInfo(net.minecraftforge.fml.loading.moddiscovery.ModFileInfo a0, net.minecraftforge.forgespi.language.IConfigurable a1, java.lang.String a2, java.lang.String a3, org.apache.maven.artifact.versioning.ArtifactVersion a4, java.lang.String a5, java.lang.String a6, java.util.Optional a7, boolean a8, java.util.Optional a9, java.util.Optional a10, net.minecraftforge.fml.loading.moddiscovery.ModInfo.Holder a11, net.minecraftforge.fml.loading.moddiscovery.ModInfo.Holder a12, java.util.Map a13) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.moddiscovery.ModInfo#<init>(Lnet/minecraftforge/fml/loading/moddiscovery/ModFileInfo;Lnet/minecraftforge/forgespi/language/IConfigurable;Ljava/lang/String;Ljava/lang/String;Lorg/apache/maven/artifact/versioning/ArtifactVersion;Ljava/lang/String;Ljava/lang/String;Ljava/util/Optional;ZLjava/util/Optional;Ljava/util/Optional;Lnet/minecraftforge/fml/loading/moddiscovery/ModInfo$Holder;Lnet/minecraftforge/fml/loading/moddiscovery/ModInfo$Holder;Ljava/util/Map;)V");
    }
    public net.minecraftforge.fml.loading.moddiscovery.ModInfo.Holder dependencies() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.moddiscovery.ModInfo#dependencies()Lnet/minecraftforge/fml/loading/moddiscovery/ModInfo$Holder;");
    }
    public boolean equals(java.lang.Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof ModInfo that)) {
            return false;
        }
        return java.util.Objects.equals(getConfigElement("modId").orElse(null),
                that.getConfigElement("modId").orElse(null));
    }
    public net.minecraftforge.fml.loading.moddiscovery.ModInfo.Holder forgeFeatures() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.moddiscovery.ModInfo#forgeFeatures()Lnet/minecraftforge/fml/loading/moddiscovery/ModInfo$Holder;");
    }
    public int hashCode() {
        return java.util.Objects.hashCode(getConfigElement("modId").orElse(null));
    }
    public  static net.minecraftforge.fml.loading.moddiscovery.ModInfo of(net.minecraftforge.fml.loading.moddiscovery.ModFileInfo a0, net.minecraftforge.forgespi.language.IConfigurable a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.moddiscovery.ModInfo#of(Lnet/minecraftforge/fml/loading/moddiscovery/ModFileInfo;Lnet/minecraftforge/forgespi/language/IConfigurable;)Lnet/minecraftforge/fml/loading/moddiscovery/ModInfo;");
    }
    // endregion forge1211gen
public static class Holder {
public Holder(java.lang.Object a0) {
    throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.moddiscovery.ModInfo.Holder#<init>(Ljava/lang/Object;)V");
}
}
    // region forge1211gen2 net/minecraftforge/fml/loading/moddiscovery/ModInfo
    public java.util.Optional<java.lang.Object> getConfigElement(java.lang.String a0) {
        return getConfigElement(new java.lang.String[] {a0});
    }
    // endregion forge1211gen2
}
