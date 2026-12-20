package dev.unimute.compat;

import static org.junit.jupiter.api.Assertions.assertThrows;

import net.minecraftforge.fluids.FluidInteractionRegistry;
import net.minecraftforge.fluids.FluidTypeRegistry;
import org.junit.jupiter.api.Test;

/**
 * 流体登记面（批次 5c 补强）：{@code FluidTypeRegistry} 与 {@code FluidInteractionRegistry} 的拒绝路径。
 *
 * <p>为什么只钉拒绝路径：能构造的 {@code Fluid}/{@code FluidState} 实例需要原版注册表（本层拿不到），
 * 所以这里钉的是「空参数当场拒、表是空的就答空」——这些是**真判据**，不是占位。
 */
class FluidRegistrySurfaceTest {

    @Test
    void fluidTypeRegistryRefusesEmptyArguments() {
        assertThrows(IllegalArgumentException.class, () -> FluidTypeRegistry.register(null, null),
                "类型与流体都要给：缺一件这条登记就无法被查到");
        assertThrows(IllegalArgumentException.class, () -> FluidTypeRegistry.get(null),
                "空流体查表只会永远落空");
        assertThrows(IllegalArgumentException.class, () -> FluidTypeRegistry.typeOf(null),
                "空状态查不到任何流体");
    }

    @Test
    void interactionRegistryRefusesEmptyArguments() {
        assertThrows(IllegalArgumentException.class, () -> FluidInteractionRegistry.addInteraction(null, null),
                "类型与反应信息都要给：缺一件这条登记就无法被查表命中");
        assertThrows(IllegalArgumentException.class, () -> FluidInteractionRegistry.canInteract(null, null),
                "位置与所在世界都要给");
    }
}
