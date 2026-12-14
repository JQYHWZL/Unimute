package dev.unimute.host.builtin;

/**
 * {@link ModelBakeryHook} 的落点：把「原版来问这个模型了」如实报出来。
 *
 * <p>本阶段（阶段①）只做一件事：每个被问到的模型打一行固定前缀的自证：
 * {@code model-bakery-hook invoked target=<模型 id> handled=false}。
 * 这一行是「钩子真的被原版调到」的唯一证据——单测能证明处理器被调用，证明不了它挂在原版装载路径上，
 * 所以阶段①的验收只认 CI 日志里的这一行。
 *
 * <p><b>这里不许改判据、也不许假装交出了模型</b>：{@code handled} 在还没有 provider 时恒为 {@code false}，
 * 等到阶段③把登记的模型接进来，{@code handled} 才会由「命中我们的模型 id」决定，
 * 那时 {@link ModelBakeryHook} 才 {@code setReturnValue}。在此之前原版行为逐字不变。
 */
public final class ModelBakeryInvocations {

    private ModelBakeryInvocations() {}

    /**
     * 原版问某个模型时调用一次。
     *
     * <p>{@code public} 不是风格问题：处理器被合进原版 {@code ModelBakery}，跨包访问非 public 成员会在
     * {@code Initializing game} 阶段抛 {@code IllegalAccessError}；{@code InjectionWiring.HANDLER_CALLS}
     * 会按 public 逐条核对。
     */
    public static void record(Object modelLocation) {
        System.out.println("model-bakery-hook invoked target=" + modelLocation + " handled=false");
    }
}
