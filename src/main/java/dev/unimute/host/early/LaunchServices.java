package dev.unimute.host.early;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * 启动服务阶段：把「扫前 / 扫后 / 校验 / 交变压器」四个位置做成可挂的次序。
 *
 * <p><b>Provenance</b>：{@code MinecraftForge-1.20.x@732411cb
 * fmlloader/src/main/java/net/minecraftforge/fml/loading/FMLServiceProvider.java:43-84}
 * （`initialize` → `beginScanning` → `completeScan` → `onLoad` → `transformers`）与
 * {@code modlauncher@10.2.4 cpw.mods.modlauncher.api.ITransformationService}（同一组方法名）。
 * <b>内部化</b>：上游的参数是 {@code IEnvironment} / {@code IModuleLayerManager} / {@code Set<String>}，
 * 那是 modlauncher 的模块层与环境模型；我们这边一次加载只有一个装配过程，所以参数换成
 * {@link Stage} 里的四个数（制品数 / 放行数 / 拒绝数 / 变压器数），阶段名与次序一字不改——
 * 对表看的正是次序，不是它们的对象图。
 *
 * <p><b>为什么这套东西不是摆设</b>：它自己是「一次加载的阶段台账」，每一次真实启动都从这里过
 * （见 {@code HostLauncher#prepare} 的四处调用），行上写的是本次扫描的真实读数。
 * 语料里没有制品声明 {@code ITransformationService}（45 件实测 0 件），所以这条形态对我们的
 * 直接需求是 0；它的价值是让我们自己的阶段次序可对表、可复核。
 */
public final class LaunchServices {

    /** 阶段名与上游逐字一致：对表的人按这几个词检索。 */
    public enum Stage {
        INITIALIZE,
        BEGIN_SCANNING,
        COMPLETE_SCAN,
        ON_LOAD,
        TRANSFORMERS
    }

    /** 一个阶段的输入事实：四个数都是本次加载的真实读数，不是占位。 */
    public record Facts(int artifacts, int accepted, int refused, int transformers) {
        public Facts {
            if (artifacts < 0 || accepted < 0 || refused < 0 || transformers < 0) {
                throw new IllegalArgumentException("阶段事实不得为负: " + this);
            }
        }
    }

    /** 一个启动服务。默认方法全空：上游同样给的是 default 实现（不实现即不参与）。 */
    public interface Service {
        String name();

        default void initialize(Facts facts) {}

        default void beginScanning(Facts facts) {}

        default void completeScan(Facts facts) {}

        default void onLoad(Facts facts) {}

        /** 交出这一阶段可用的早期变压器（上游 {@code transformers()}）。 */
        default List<EarlyTransforms.Transformer> transformers() {
            return List.of();
        }
    }

    private static final List<Service> SERVICES = new ArrayList<>();
    private static final List<String> EVIDENCE = new ArrayList<>();

    private LaunchServices() {}

    /** 装服务（登记序即调用序；重名拒绝——两个同名服务会让台账分不清是谁那一行）。 */
    public static void install(List<Service> services) {
        Objects.requireNonNull(services, "services");
        List<String> seen = new ArrayList<>();
        for (Service known : SERVICES) {
            seen.add(known.name());
        }
        for (Service service : services) {
            Objects.requireNonNull(service, "service");
            if (service.name() == null || service.name().isBlank()) {
                throw new IllegalArgumentException("启动服务的 name 不得为空：台账按它点名");
            }
            if (seen.contains(service.name())) {
                throw new IllegalArgumentException("启动服务重名: " + service.name());
            }
            seen.add(service.name());
            SERVICES.add(service);
        }
    }

    /**
     * 推进一个阶段：按登记序调每个服务，逐个留一行。
     *
     * <p>服务抛出时**停用它并继续**：一个观测用的服务把整次启动打死，比它漏报一条更糟；
     * 行上带码，读者能看出「这一阶段谁没跑成」。
     */
    public static void run(Stage stage, Facts facts) {
        Objects.requireNonNull(stage, "stage");
        Objects.requireNonNull(facts, "facts");
        // 阶段行无条件打：它讲的是「本次加载经过了哪几个阶段、每个阶段那一刻的读数」，
        // 与有没有服务无关。服务是扩展点，语料里 0 件制品用过（45 件实测），但阶段次序每一次都要能对表。
        EVIDENCE.add("launch-service phase=" + stage + " services=" + SERVICES.size()
                + " artifacts=" + facts.artifacts() + " accepted=" + facts.accepted()
                + " refused=" + facts.refused() + " transformers=" + facts.transformers());
        int order = 0;
        for (Service service : SERVICES) {
            try {
                switch (stage) {
                    case INITIALIZE -> service.initialize(facts);
                    case BEGIN_SCANNING -> service.beginScanning(facts);
                    case COMPLETE_SCAN -> service.completeScan(facts);
                    case ON_LOAD -> service.onLoad(facts);
                    case TRANSFORMERS -> {
                        List<EarlyTransforms.Transformer> given = service.transformers();
                        if (given != null && !given.isEmpty()) {
                            EarlyTransforms.install(given);
                        }
                    }
                }
                EVIDENCE.add("launch-service phase=" + stage + " order=" + order + " service=" + service.name()
                        + " state=OK artifacts=" + facts.artifacts() + " accepted=" + facts.accepted()
                        + " refused=" + facts.refused() + " transformers=" + facts.transformers());
            } catch (RuntimeException | LinkageError thrown) {
                reportDefect(stage, order, service.name(), thrown);
            }
            order++;
        }
    }

    /** 失败汇：一个服务在这一阶段失败，只停它自己（唯一的失败汇，SC008）。 */
    private static void reportDefect(Stage stage, int order, String serviceName, Throwable thrown) {
        EVIDENCE.add("launch-service phase=" + stage + " order=" + order + " service=" + serviceName
                + " state=FAILED detail=" + thrown.getClass().getName()
                + (thrown.getMessage() == null ? "" : ": " + thrown.getMessage()));
    }

    /** 本次启动的阶段台账行（顺序即发生顺序）。 */
    public static List<String> evidenceLines() {
        return List.copyOf(EVIDENCE);
    }

    /** 本次启动装了几个服务。 */
    public static int size() {
        return SERVICES.size();
    }

    /** 装配最开始调：清空服务与台账。 */
    public static void reset() {
        SERVICES.clear();
        EVIDENCE.clear();
    }
}
