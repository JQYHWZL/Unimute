package dev.unimute.coexist;

import dev.unimute.host.HostClassLoader;
import dev.unimute.ir.UmIr;
import dev.unimute.merge.InjectionMerge;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Consumer;

/**
 * 主流程入口的房间路径：{@code UNIMUTE_COEXIST=1} 时把同一 mod id 的多个加载器变体放进一间房，
 * 让它们的输出过 {@link OutputGate}；未开启时是<b>空操作</b>（不打印、不建房间，行为与接线前一致）。
 *
 * <p>房间边界与宿主约束：宿主的容器按 mod id 唯一（{@code HostRunner.containerPlan} 的既有口径），
 * 所以房间路径把多份「不同 payload 的原件」收进同一间房做输出收敛与冲突判定；通过之后宿主容器装载
 * 房间的规范变体（按制品名字典序第一个），不再向玩家弹「用哪一份」的选择框。
 *
 * <p>输出来自转换后的 UMIR：每个 {@code mixin} 注入目标映射成一条 {@link OutputClaim.Injection}；
 * 同一变体队伍里同一声明身份（同一注入点、同一声明语义）的去重与冲突全由既有
 * {@code InjectionMerge} + {@code FailureClassifier} 判定。
 */
public final class CoexistPath {

    private final boolean active;

    private final List<CoexistRoom> rooms;

    private final Map<String, String> canonicalByModId;

    private final List<String> log;

    private CoexistPath(
            boolean active, List<CoexistRoom> rooms, Map<String, String> canonicalByModId, List<String> log) {
        this.active = active;
        this.rooms = rooms;
        this.canonicalByModId = canonicalByModId;
        this.log = log;
    }

    /** 未开启时的空路径：不产生任何日志与房间。 */
    public static CoexistPath inactive() {
        return new CoexistPath(false, List.of(), Map.of(), List.of());
    }

    /**
     * 按开关决定是否走房间路径。
     *
     * @param mods           本次转换通过的 UMIR 模组列表
     * @param jarsByFileName 制品文件名 → 路径（读变体类表用；缺路径时该变体类表为空）
     * @param mode           显式开关（来自环境变量或参数）
     * @param alert          冲突弹窗接缝
     * @param out            启动摘要输出
     * @throws CoexistConflictException 输出不重合但冲突：立刻停止（带结构化错误行）
     */
    public static CoexistPath open(
            List<UmIr.Mod> mods,
            Map<String, Path> jarsByFileName,
            CoexistMode mode,
            CoexistAlert alert,
            Consumer<String> out)
            throws IOException {
        Objects.requireNonNull(mods, "mods");
        Objects.requireNonNull(jarsByFileName, "jarsByFileName");
        Objects.requireNonNull(mode, "mode");
        Objects.requireNonNull(alert, "alert");
        Objects.requireNonNull(out, "out");
        if (!mode.enabled()) {
            return inactive();
        }
        out.accept(mode.summaryLine());
        Map<String, List<UmIr.Mod>> byId = new TreeMap<>();
        for (UmIr.Mod mod : mods) {
            byId.computeIfAbsent(mod.mod().id(), unused -> new ArrayList<>()).add(mod);
        }
        List<CoexistRoom> rooms = new ArrayList<>();
        Map<String, String> canonical = new TreeMap<>();
        List<String> log = new ArrayList<>();
        for (Map.Entry<String, List<UmIr.Mod>> entry : byId.entrySet()) {
            List<UmIr.Mod> variants = originalVariants(entry.getValue());
            if (variants.size() < 2) {
                continue;
            }
            CoexistRoom room = openRoom(entry.getKey(), variants, jarsByFileName, mode, alert, out);
            OutputGate.Result.Applied applied = room.applyOutputsOrStop();
            rooms.add(room);
            log.addAll(applied.log());
            String canonicalArtifact = room.variants().stream()
                    .map(CoexistVariant::artifact)
                    .sorted()
                    .toList()
                    .get(0);
            canonical.put(entry.getKey(), canonicalArtifact);
            String line = "COEXIST_ROOM mod=" + entry.getKey()
                    + " variants=" + room.variants().stream().map(CoexistVariant::variantId).sorted().toList()
                    + " applied=" + applied.entries().size()
                    + " coincided=" + applied.coincided().size()
                    + " kept=" + canonicalArtifact
                    + " experimental=" + mode.experimental();
            log.add(line);
            out.accept(line);
            for (String appliedLine : applied.log()) {
                out.accept(appliedLine);
            }
        }
        return new CoexistPath(true, List.copyOf(rooms), Map.copyOf(canonical), List.copyOf(log));
    }

    public boolean active() {
        return active;
    }

    public List<CoexistRoom> rooms() {
        return rooms;
    }

    /** 房间的规范变体制品名（按名字典序取第一个）；没有房间的 mod id 返回空串。 */
    public String canonicalArtifact(String modId) {
        return canonicalByModId.getOrDefault(modId, "");
    }

    /** 有房间的 mod id 集合（容器层据此把这些 id 的全部变体同时装载）。 */
    public Set<String> roomModIds() {
        return Set.copyOf(canonicalByModId.keySet());
    }

    public List<String> log() {
        return log;
    }

    private static List<UmIr.Mod> originalVariants(List<UmIr.Mod> units) {
        Map<String, UmIr.Mod> unique = new LinkedHashMap<>();
        for (UmIr.Mod unit : units) {
            if (unit.artifact().fileName().contains("!/")) {
                continue;
            }
            unique.putIfAbsent(unit.artifact().fileName() + "|" + unit.artifact().sha256(), unit);
        }
        List<UmIr.Mod> originals = new ArrayList<>(unique.values());
        originals.sort(Comparator.comparing(unit -> unit.artifact().fileName()));
        return originals;
    }

    private static CoexistRoom openRoom(
            String modId,
            List<UmIr.Mod> variants,
            Map<String, Path> jarsByFileName,
            CoexistMode mode,
            CoexistAlert alert,
            Consumer<String> out)
            throws IOException {
        List<UmIr.Mod> sorted = new ArrayList<>(variants);
        sorted.sort(Comparator.comparing(unit -> unit.artifact().fileName()));
        Map<String, String> variantIds = new LinkedHashMap<>();
        Set<String> used = new TreeSet<>();
        for (UmIr.Mod unit : sorted) {
            String base = unit.artifact().fileName();
            String candidate = base;
            if (!used.add(candidate)) {
                candidate = base + "#" + sha8(unit.artifact().sha256());
                used.add(candidate);
            }
            variantIds.put(base + "|" + unit.artifact().sha256(), candidate);
        }
        Map<String, Map<String, byte[]>> classesByVariant = new LinkedHashMap<>();
        for (UmIr.Mod unit : sorted) {
            String variantId = variantIds.get(unit.artifact().fileName() + "|" + unit.artifact().sha256());
            Path jar = jarsByFileName.get(unit.artifact().fileName());
            Map<String, byte[]> classes = Map.of();
            if (jar != null) {
                classes = HostClassLoader.readClasses(jar);
            }
            classesByVariant.put(variantId, classes);
        }
        Set<String> sharedApi = commonClassNames(classesByVariant);
        List<CoexistVariant> built = new ArrayList<>();
        for (UmIr.Mod unit : sorted) {
            String variantId = variantIds.get(unit.artifact().fileName() + "|" + unit.artifact().sha256());
            built.add(new CoexistVariant(
                    variantId,
                    unit.sourceLoader(),
                    unit.artifact().fileName(),
                    classesByVariant.get(variantId),
                    sharedApi,
                    outputsOf(unit, variantId)));
        }
        Map<String, String> declarations = new LinkedHashMap<>();
        declarations.put("modId", modId);
        declarations.put("variants", String.join(",", sorted.stream()
                .map(unit -> unit.artifact().fileName())
                .toList()));
        RoomInput input = new RoomInput("coexist:" + modId, declarations);
        out.accept("COEXIST_ROOM_OPEN mod=" + modId + " variants=" + built.size()
                + " sharedApi=" + sharedApi.size());
        return CoexistRoom.open(modId, mode, input, built, alert);
    }

    private static Set<String> commonClassNames(Map<String, Map<String, byte[]>> classesByVariant) {
        List<Set<String>> all = new ArrayList<>();
        for (Map<String, byte[]> classes : classesByVariant.values()) {
            Set<String> names = new TreeSet<>();
            for (String name : classes.keySet()) {
                names.add(CoexistKeys.normalizeClass(name));
            }
            all.add(names);
        }
        if (all.isEmpty()) {
            return Set.of();
        }
        Set<String> common = new TreeSet<>(all.get(0));
        for (int index = 1; index < all.size(); index++) {
            common.retainAll(all.get(index));
        }
        return Set.copyOf(common);
    }

    private static List<OutputClaim> outputsOf(UmIr.Mod mod, String variantId) {
        List<OutputClaim> outputs = new ArrayList<>();
        for (UmIr.MixinConfig config : mod.mixins()) {
            for (UmIr.MixinClass mixin : config.mixins()) {
                for (UmIr.InjectionTarget target : mixin.injectionTargets()) {
                    int priority = mixin.effectivePriority(config, target.member());
                    String source = variantId + ":" + target.origin().loader() + ":"
                            + target.origin().path() + target.origin().pointer();
                    possibleKind(target.strategy()).ifPresent(kind -> outputs.add(new OutputClaim.Injection(
                            variantId,
                            mixin.className(),
                            target.targetClass(),
                            target.member(),
                            "",
                            kind,
                            target.strategy().name(),
                            "",
                            -1,
                            "",
                            priority,
                            source)));
                }
            }
        }
        return List.copyOf(outputs);
    }

    private static Optional<InjectionMerge.Kind> possibleKind(UmIr.InjectionStrategy strategy) {
        return switch (strategy) {
            case OVERWRITE -> Optional.of(InjectionMerge.Kind.OVERWRITE);
            case INJECT -> Optional.of(InjectionMerge.Kind.INJECT);
            case REDIRECT -> Optional.of(InjectionMerge.Kind.REDIRECT);
            case MODIFY_ARG -> Optional.of(InjectionMerge.Kind.MODIFY_ARG);
            case MODIFY_VARIABLE -> Optional.of(InjectionMerge.Kind.MODIFY_VARIABLE);
            case MODIFY_CONSTANT -> Optional.of(InjectionMerge.Kind.MODIFY_CONSTANT);
            case MODIFY_EXPRESSION_VALUE -> Optional.of(InjectionMerge.Kind.MODIFY_EXPRESSION_VALUE);
            case MODIFY_RETURN_VALUE -> Optional.of(InjectionMerge.Kind.MODIFY_RETURN_VALUE);
            case ACCESSOR, INVOKER -> Optional.empty();
        };
    }

    private static String sha8(String sha) {
        return sha.length() > 8 ? sha.substring(0, 8) : sha;
    }
}
