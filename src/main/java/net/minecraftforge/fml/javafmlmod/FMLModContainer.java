package net.minecraftforge.fml.javafmlmod;

import java.lang.ModuleLayer;
import net.minecraftforge.eventbus.EventBus;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.forgespi.language.IModInfo;
import net.minecraftforge.forgespi.language.ModFileScanData;
import net.minecraftforge.fml.ModContainer;

/**
 * 上游 Forge 47.4.28 的 {@code net.minecraftforge.fml.javafmlmod.FMLModContainer}：
 * 用 Java（{@code @Mod} 注解）写的那类模组的容器。
 *
 * <h2>基准与参考（借鉴，不是移植）</h2>
 *
 * <p>参考实现：{@code MinecraftForge/MinecraftForge} 的 {@code 1.20.x} 分支
 * {@code src/main/java/net/minecraftforge/fml/javafmlmod/FMLModContainer.java}。行为三层：
 * 构造时把 {@code IModInfo} 记下来并把自己的事件总线交出去；{@code acceptEvent} 把事件投到那条总线上；
 * {@code matches(Object)} 判「这个对象是不是本容器里的模组实例」。
 *
 * <h2>语料引用与对齐（基线 MEMBER 行）</h2>
 *
 * <p>45 件语料里本类是**类型引用**；5 个成员：
 * {@code <init>(IModInfo, String, ModFileScanData, ModuleLayer)}、{@code acceptEvent(Event)}、
 * {@code getEventBus()IEventBus}、{@code getMod()Object}、{@code matches(Object)Z}。
 *
 * <p><b>实现了</b>：构造器（把 modId/namespace 交给父类 {@link ModContainer}）、
 * {@link #acceptEvent}（真投递到本容器的事件总线）、{@link #getEventBus()}（**真的那条总线**，
 * 同一个容器多次问拿到同一实例）、{@link #matches}（按模组实例判等——我们从不实例化模组，所以除自身外都答 false）。
 *
 * <p><b>没实现</b>：{@link #getMod()}。上游会在容器构造时反射造出 {@code @Mod} 类的实例，本仓**没有那条实例化路径**；
 * 返回 {@code null} 会让「模组实例还没造好」与「这个容器没有模组」变得无法区分，所以抛
 * {@link UnsupportedOperationException} 并点名。
 */
public class FMLModContainer extends ModContainer {

    private final IModInfo modInfo;

    private final ModFileScanData scanData;

    private final ModuleLayer layer;

    private final IEventBus eventBus = new EventBus();

    public FMLModContainer(IModInfo info, String className, ModFileScanData modFileScanData, ModuleLayer gameLayer) {
        super(info == null ? "" : info.getModId(), info == null ? "" : info.getNamespace());
        if (info == null) {
            throw new IllegalArgumentException("IModInfo 不得为空：没有它这个容器连自己的 id 都没有");
        }
        this.modInfo = info;
        this.scanData = modFileScanData;
        this.layer = gameLayer;
    }

    /** 上游：投一条事件到本容器自己的总线。 */
    protected void acceptEvent(Event event) {
        if (event == null) {
            throw new IllegalArgumentException("事件不得为空：投一条 null 等于让订阅者静默收不到任何东西");
        }
        eventBus.post(event);
    }

    /** 上游：本容器的事件总线（同一个容器多次问拿到同一实例）。 */
    public IEventBus getEventBus() {
        return eventBus;
    }

    /**
     * @throws UnsupportedOperationException 恒抛：本仓没有「反射造 @Mod 实例」那条路径（见类注释）
     */
    public Object getMod() {
        throw new UnsupportedOperationException(
                "net.minecraftforge.fml.javafmlmod.FMLModContainer#getMod: 本仓不实例化 @Mod 类（没有那条反射路径），"
                        + "返回 null 会让「还没造好」与「没有模组」无法区分");
    }

    /** 上游语义：这个对象是不是本容器里的模组实例。我们从不实例化，因此除自身外都答 false。 */
    public boolean matches(Object mod) {
        return mod == this;
    }

    public IModInfo getModInfo() {
        return modInfo;
    }

    /** 构造时拿到的扫描数据（可能为 {@code null}：上游允许只给元数据）。 */
    public ModFileScanData getScanData() {
        return scanData;
    }

    /** 构造时拿到的游戏模块层（可能为 {@code null}：早期装配阶段还没有层）。 */
    public ModuleLayer getLayer() {
        return layer;
    }
}
