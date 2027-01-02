/**
 * upstream: net.minecraftforge:forge:1.20.1-47.4.28 / 1.21.1-52.1.20（见 tools/shim-surface/upstream-src.manifest）
 */
package net.minecraftforge.fml.loading;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraftforge.forgespi.language.IModInfo;
import net.minecraftforge.fml.loading.moddiscovery.ModFile;
import net.minecraftforge.fml.loading.moddiscovery.ModFileInfo;

/**
 * 「你加载了哪些模组」——由**我们**作答（对标 Forge 1.20.1-47.4.28 的
 * {@code net.minecraftforge.fml.loading.LoadingModList}）。
 *
 * <p>这条属于唯一主导原则里「加载器身份查询由我们作答」：模组问这个是为了分支
 * （真机：flywheel 的 {@code isModLoaded} 就是 {@code LoadingModList.get().getModFileById(id) != null}），
 * 所以**答案必须来自我们自己的装载台账**，不是空表、不是假值。
 *
 * <p><b>为什么不抛 {@code UnsupportedOperationException}</b>：这一族与「我没实现的成员」是两个方向。
 * 成员没实现可以抛；但「你加载了哪些模组」这个问题我们**必须能答**——它答 null/空表的后果是
 * 模组以为自己没被装上，于是走上一条不存在的兼容分支；抛出去则是模组直接死。两者都是把
 * 「我们没做」变成模组的症状，而真相在这边。
 *
 * <p><b>查不到就答 {@code null}（上游语义）</b>：{@code getModFileById} 在没这个模组时上游返回 null，
 * 模组据此分支。这里照抄，不抛。
 *
 * <p><b>答案来源是 {@code FabricModIndex}（本次装配写进去的那张模组表）</b>，不是
 * {@code ForgeModContainers} 的容器缓存：后者为「被问到的任何 id」都建一个容器
 * （{@code forMod} 的 {@code computeIfAbsent}），拿它当清单会把查不到的 id 也算成已加载。
 *
 * <p><b>一个制品一个 {@code ModFile}</b>：上游是「文件 → 其中的模组」，所以这里按台账里的制品路径分组
 * （{@code ModContainer#getRootPaths()}），一个文件一个 {@link ModFileInfo}，多 modId 的制品合在一份里
 * ——这正是上游 {@code ModList#getModFiles()} 的形状。按 modId 各建一份会让同一个 jar 出现多次，
 * 而 {@code getAllScanData()} 会因此把同一个文件的类扫两遍。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public class LoadingModList {

    private static final LoadingModList INSTANCE = new LoadingModList();

    private LoadingModList() {}

    /** 上游的静态入口：返回本进程这一份视图（答案在每次取用时从台账读，不缓存）。 */
    public static LoadingModList get() {
        return INSTANCE;
    }

    /**
     * 某个模组所在的文件信息；没有这个模组时返回 {@code null}（上游语义，模组正靠它分支）。
     *
     * <p><b>没有 null 守卫是有意的</b>：上游这一句就是一次 {@code HashMap.get(modId)}——传 null 得到 null，
     * 那是「这个模组不存在」这个答案本身，不是需要拦下的异常输入。守卫会让这条答案变成一个「我们拒绝回答」
     * 的分支，而模组读到的两者一模一样；真正的修法是让表**容忍 null 键**（{@link java.util.LinkedHashMap}），
     * 于是「查不到就 null」是结构性的，不靠 if 兜。
     *
     * <p><b>「装着的模组」之外还有上游必答的两条伪模组（{@code minecraft} / {@code forge}）</b>：
     * 上游 Forge 的列表里它们一直在（{@code FMLLoader} 建的 {@code minecraft} 与 {@code forge} 模组），
     * 模组据此分支也据此取版本——真机：BadOptimizations 的 {@code PlatformMethods#getMinecraftVersion} 就是
     * {@code LoadingModList.get().getModFileById("minecraft").versionString()}，返回 null 时它在
     * {@code <clinit>} 里以 {@code ExceptionInInitializerError} 炸掉（插件 {@code BOMixinPlugin} 的静态初始化
     * 走的就是这条路）。答案取自身份表 {@link dev.unimute.host.LoaderIdentity}（版本只有那一个来源）。
     *
     * @param modId 模组 id（与 {@code fabric.mod.json} / {@code mods.toml} 里那个一致）
     */
    public ModFileInfo getModFileById(String modId) {
        ModFileInfo file = fileByModId().get(modId);
        if (file != null) {
            return file;
        }
        String version = switch (String.valueOf(modId)) {
            case "minecraft" -> dev.unimute.host.LoaderIdentity.minecraft();
            case "forge" -> dev.unimute.host.LoaderIdentity.versionOf("forge");
            default -> null;
        };
        if (version == null) {
            return null;
        }
        IModInfo info = dev.unimute.host.shims.ForgeModContainers.info(
                modId, modId, modId, version, List.of());
        return (ModFileInfo) new ModFile(dev.unimute.host.FabricModIndex.gameDir(), List.of(info))
                .getModFileInfo();
    }

    /** 本次加载的全部文件信息（一个制品一份，顺序按制品路径，确定性）。 */
    public List<ModFileInfo> getModFiles() {
        return List.copyOf(files().values());
    }

    /** 本次加载的全部模组元数据（顺序按 modId，确定性）。 */
    public List<IModInfo> getMods() {
        List<IModInfo> mods = new ArrayList<>();
        for (ModFileInfo file : files().values()) {
            mods.addAll(file.getMods());
        }
        mods.sort(java.util.Comparator.comparing(IModInfo::getModId));
        return List.copyOf(mods);
    }

    /**
     * 扫描阶段的预装载错误（上游 {@code javap -p -s}: {@code ()Ljava/util/List;}，元素是
     * {@link EarlyLoadingException}）。
     *
     * <p><b>这张表在本宿主上结构性为空</b>，不是「我们没实现」：描述符读不动、元数据缺失、依赖不满足的
     * 制品在进入装载之前就被拒绝（判决 {@code REFUSED} + 拒绝码），不会出现在这次加载里；能走到
     * {@code LoadingModList} 的模组都已经通过检查。所以这里交出空表是**事实**——
     * 「本次没有预装载错误」——而不是把一个未知说成零。
     *
     * <p>它与「能力缺口」是两回事：我们没实现的注解/声明走缺口台账（{@code gaps>0}），不进这张表。
     * 把缺口塞进这里会让模组以为自己的制品坏了。
     */
    public List<EarlyLoadingException> getErrors() {
        return List.of();
    }

    /**
     * 台账快照：本次装载的模组，按 modId 排序（{@link TreeMap}）。
     *
     * <p>每项都从 {@code FabricModIndex} 取（那里才有制品路径），modId 清单取自
     * {@code ForgeModContainers#loadedModIds()}——两者都在 {@code openModLoaders} 那一次装配里写定，
     * 所以「容器缓存里有个 id、台账里却没有」只可能是我们自己的记账出错，抛而不是跳过。
     *
     * <p>每次取用时重算，不缓存：台账是唯一答案来源，缓存一份就会与它漂移。
     */
    private static Map<String, net.fabricmc.loader.api.ModContainer> loadedById() {
        Map<String, net.fabricmc.loader.api.ModContainer> byId = new TreeMap<>();
        java.util.Optional<java.util.Collection<net.fabricmc.loader.api.ModContainer>> installed =
                dev.unimute.host.FabricModIndex.containers();
        if (installed.isPresent()) {
            // 台账在 preflight 就装配（{@code LoaderPipeline#preflight} 特意早于插件门控），而 Forge 容器
            // 要等 {@code HostRunner#openModLoaders} 才声明。插件 {@code onLoad} 在这种时刻就会问
            // 「装了这个模组吗」（BadOptimizations 的 Config 静态初始化读 {@code mods.toml} 模板即是），
            // 所以这里的答案来源必须是台账本身，不能是还没声明的那一份容器缓存。
            for (net.fabricmc.loader.api.ModContainer each : installed.get()) {
                byId.put(each.getMetadata().getId(), each);
            }
            return byId;
        }
        for (String modId : dev.unimute.host.shims.ForgeModContainers.loadedModIds()) {
            byId.put(modId, dev.unimute.host.FabricModIndex.container(modId)
                    .orElseThrow(() -> new IllegalStateException("模组 " + modId
                            + " 在容器缓存里有、在装载台账里没有：两份账不一致，不拿其中一份冒充答案")));
        }
        return byId;
    }

    /** 制品路径 → 文件信息（路径序，确定性）。每次取用时重算，理由同上。 */
    private static Map<Path, ModFileInfo> files() {
        Map<Path, List<IModInfo>> modsByFile = new TreeMap<>();
        for (Map.Entry<String, net.fabricmc.loader.api.ModContainer> each : loadedById().entrySet()) {
            modsByFile.computeIfAbsent(rootsOf(each.getKey(), each.getValue()), path -> new ArrayList<>())
                    .add(infoOf(each.getKey()));
        }
        Map<Path, ModFileInfo> byPath = new LinkedHashMap<>();
        for (Map.Entry<Path, List<IModInfo>> each : modsByFile.entrySet()) {
            // 取回的是我们自己的实现（ModFile#getModFileInfo 的公开返回类型必须是上游的 IModFileInfo，
            // 这里按已知实现收窄，不靠改公开类型取巧）。
            ModFileInfo info = (ModFileInfo) new ModFile(each.getKey(), each.getValue()).getModFileInfo();
            for (IModInfo mod : info.getMods()) {
                if (mod instanceof net.minecraftforge.fml.loading.moddiscovery.ModInfo own) {
                    own.attachOwningFile(info);
                }
            }
            byPath.put(each.getKey(), info);
        }
        return byPath;
    }

    /** modId → 它所在的那个文件；同一份文件里的多个模组指向同一个 {@code ModFileInfo}。 */
    private static Map<String, ModFileInfo> fileByModId() {
        Map<String, ModFileInfo> byId = new LinkedHashMap<>();
        for (ModFileInfo info : files().values()) {
            for (IModInfo mod : info.getMods()) {
                byId.put(mod.getModId(), info);
            }
        }
        return byId;
    }

    /**
     * 台账里这个模组的制品路径。
     *
     * <p><b>不是恰好一个就抛</b>：制品是从磁盘打开的，路径一定有过，所以「没有路径」是我们自己的记账错误，
     * 不是模组的属性，静默跳过会让 {@code getModFiles()} 少一个文件而没人知道；而一个模组对应多个根路径
     * 在上游「一个文件一份信息」的模型里没有对应物，挑其中一个就是拿一份假文件冒充。
     */
    private static Path rootsOf(String modId, net.fabricmc.loader.api.ModContainer container) {
        List<Path> roots = container.getRootPaths();
        if (roots.size() != 1) {
            throw new IllegalStateException("模组 " + modId + " 的制品根路径不是恰好一个: " + roots
                    + "（一个文件一份 ModFileInfo，多根没有对应物，不挑一个冒充）");
        }
        return roots.get(0);
    }

    /**
     * 台账里那一个模组的元数据视图。
     *
     * <p><b>元素类型必须是上游的 {@code ModInfo}</b>：模组拿 {@code LoadingModList#getMods()} 是当
     * {@code List<ModInfo>} 用来遍历的（真机 BadOptimizations 的 {@code ForgePlatformMethods} 写
     * {@code for (ModInfo mod : modList.getMods())}），给出别种 {@code IModInfo} 实现会在那里
     * {@code ClassCastException}——它同样炸在模组的 {@code <clinit>} 里，长相与「模组自己的代码坏了」
     * 一模一样。此前这里返回的是 {@code ModInfoView}。
     *
     * <p>台账里记的 id / 显示名 / 版本是这里的唯一来源：运行期容器那一份要等
     * {@code openModLoaders} 声明之后才答得出，而插件 {@code onLoad} 早于那一步（见 {@link #loadedById()}）。
     */
    private static IModInfo infoOf(String modId) {
        net.fabricmc.loader.api.ModContainer container = dev.unimute.host.FabricModIndex.container(modId)
                .orElseThrow(() -> new IllegalStateException("模组 " + modId
                        + " 在容器缓存里有、在装载台账里没有：两份账不一致，不拿其中一份冒充答案"));
        net.fabricmc.loader.api.metadata.ModMetadata metadata = container.getMetadata();
        com.electronwill.nightconfig.core.Config config = com.electronwill.nightconfig.core.Config.inMemory();
        config.set("modId", modId);
        config.set("displayName", metadata.getName());
        config.set("namespace", modId.replace('-', '_'));
        config.set("version", metadata.getVersion().getFriendlyString());
        return new net.minecraftforge.fml.loading.moddiscovery.ModInfo(
                new net.minecraftforge.fml.loading.moddiscovery.NightConfigWrapper(config));
    }
    // region generated by tools/shim-gen from net.minecraftforge:fmlloader:1.20.1-47.4.28 sha256=9c26db7ee5ae50e0d3d493fe2f07dd4a10d61c1e678203af97986e45c269f414；不要手改，改请改生成器
    public java.util.Enumeration<java.net.URL> findAllURLsForResource(String resName) {
        final String resourceName = resName.startsWith("/") ? resName.substring(1) : resName;
        final java.util.List<ModFileInfo> files = getModFiles();
        return new java.util.Enumeration<java.net.URL>() {
            private final java.util.Iterator<ModFileInfo> modFileIterator = files.iterator();
            private java.net.URL next;

            @Override
            public boolean hasMoreElements() {
                if (this.next != null) {
                    return true;
                }
                this.next = this.findNextURL();
                return this.next != null;
            }

            @Override
            public java.net.URL nextElement() {
                if (this.next == null) {
                    this.next = this.findNextURL();
                    if (this.next == null) {
                        throw new java.util.NoSuchElementException();
                    }
                }
                java.net.URL result = this.next;
                this.next = null;
                return result;
            }

            private java.net.URL findNextURL() {
                while (this.modFileIterator.hasNext()) {
                    ModFileInfo next = this.modFileIterator.next();
                    java.nio.file.Path resource = next.getFile().findResource(resourceName);
                    if (resource == null || !java.nio.file.Files.exists(resource)) {
                        continue;
                    }
                    return cpw.mods.modlauncher.api.LamdbaExceptionUtils.uncheck(
                            () -> new java.net.URL("modjar://"
                                    + next.getMods().get(0).getModId() + "/" + resourceName));
                }
                return null;
            }
        };
    }
    public java.nio.file.Path findResource(java.lang.String a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.LoadingModList#findResource(Ljava/lang/String;)Ljava/nio/file/Path;");
    }
    public java.util.List getBrokenFiles() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.LoadingModList#getBrokenFiles()Ljava/util/List;");
    }
    public void setBrokenFiles(java.util.List a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.LoadingModList#setBrokenFiles(Ljava/util/List;)V");
    }
    // endregion generated by tools/shim-gen

    public static LoadingModList of(java.util.List a0, java.util.List a1,
            net.minecraftforge.fml.loading.EarlyLoadingException a2) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " LoadingModList.of：本宿主不走 FML 的模组列表排序链（LoadingModList 由台账读）");
    }

    public void addCoreMods() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " LoadingModList.addCoreMods：本宿主没有 coremod 装配链");
    }

    public void addAccessTransformers() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " LoadingModList.addAccessTransformers：本宿主没有 FML 的 AT 装配链");
    }

    public void addForScanning(net.minecraftforge.fml.loading.moddiscovery.BackgroundScanHandler a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " LoadingModList.addForScanning：本宿主没有 FML 的后台扫描装配链");
    }
}
