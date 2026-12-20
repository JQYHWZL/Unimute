package dev.unimute.host.builtin;

import java.util.Optional;
import net.minecraft.class_1297;
import net.minecraft.class_5568;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;

/**
 * {@code EntityJoinLevelEvent} 的派发：原版 {@code PersistentEntitySectionManager#addEntity} 的 HEAD。
 *
 * <h2>为什么是这一处（一个锚点管两张等级）</h2>
 *
 * <p>实体「进入世界」在 1.20.1 有两条路：{@code ServerLevel#addPlayer} 与 {@code ClientLevel#addEntity}，
 * 但它们最后都落到 {@code PersistentEntitySectionManager#addEntity(T, boolean)}（{@code class_5579#method_31820}）。
 * 上游 Forge 正是在这一处发起 {@code EntityJoinLevelEvent}，因此一个注入点同时覆盖客户端与服务端，
 * 不会出现「单机收到、联机收不到」这种半截语义。
 *
 * <h2>可取消 = 这次实体不进世界</h2>
 *
 * <p>上游类上有 {@code @Cancelable}，补丁在 {@code addEntity} 开头判取消：取消即 {@code return false}，
 * 实体既不进实体表也不进区块。我们的 {@link #shouldSkipAdd} 返回值就是这个 {@code false}——
 * **取消必须是「这次没加进去」，不能只发一个事件然后把实体照原样塞进去**。
 *
 * <h2>为什么形参是 {@code Object}</h2>
 *
 * <p>{@code addEntity} 的形参类型在字节码里被擦成 {@code EntityAccess}（{@code class_5568}），但真正传进来的
 * 永远是 {@code Entity}（{@code class_1297} 实现了 {@code EntityAccess}）。事件构造要的是那个实体，
 * 所以这里窄化一次；窄化失败（真的是非实体访问）时**不派发**——事件讲的就是实体，替一个非实体发一条
 * 「实体进入世界」是编造。这条判据由 {@code GameEventDispatchTest} 的反例钉住。
 */
public final class EntityJoinLevelDispatch {

    private EntityJoinLevelDispatch() {
    }

    /**
     * {@code addEntity} 的 HEAD：派发 {@code EntityJoinLevelEvent}。
     *
     * @param access         这次要加进去的那个访问对象（运行期是实体）
     * @param loadedFromDisk 来自存档（上游 public final 字段 {@code loadedFromDisk}）
     * @return 是否跳过这次加世界（上游语义：被取消即 {@code return false}）
     */
    public static boolean shouldSkipAdd(Object access, boolean loadedFromDisk) {
        return asEntity(access)
                .map(entity -> {
                    EntityJoinLevelEvent event =
                            new EntityJoinLevelEvent(entity, entity.method_37908(), loadedFromDisk);
                    dev.unimute.host.EventDispatch.post(event);
                    return event.isCanceled();
                })
                .orElse(false);
    }

    /** 只有实现了 {@code EntityAccess} 的实体才谈得上「进入世界」；非实体访问对象给空。 */
    private static Optional<class_1297> asEntity(Object access) {
        return access instanceof class_1297 entity ? Optional.of(entity) : Optional.empty();
    }

    /** 这条注入点约定收到的类型（{@code javap -s} 的 {@code (Lnet/minecraft/class_5568;Z)Z}）。 */
    public static final Class<?> ACCESS_TYPE = class_5568.class;
}
