package net.minecraftforge.common.crafting;

import com.google.gson.JsonObject;
import java.util.function.Consumer;
import net.minecraft.class_161;
import net.minecraft.class_7225;
import net.minecraft.class_8779;
import net.minecraftforge.common.crafting.conditions.ICondition;

/**
 * 上游 Forge 52.1.20 的 {@code ConditionalAdvancement}（1.21.1 线覆盖层）。
 *
 * <p>1.21.1 的进度引用是 {@code AdvancementHolder}（{@code class_8779}），1.20.1 的 {@code FinishedRecipe}
 * （{@code class_2444}）已删除；这里按 1.21.1 上游的声明面落，语义未实现即抛。
 */
public class ConditionalAdvancement {

    public static Builder builder() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " 1.21.1 的 ConditionalAdvancement.builder()，语义未实现");
    }

    public static class Builder {

        public Builder advancement(JsonObject json) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 1.21.1 的 ConditionalAdvancement.Builder#advancement(JsonObject)，语义未实现");
        }

        public Builder advancement(Consumer<Consumer<class_161.class_162>> callable) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 1.21.1 的 ConditionalAdvancement.Builder#advancement(Consumer)，语义未实现");
        }

        public Builder advancement(class_161.class_162 adv) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 1.21.1 的 ConditionalAdvancement.Builder#advancement(Advancement.Builder)，语义未实现");
        }

        public Builder advancement(class_8779 holder) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 1.21.1 的 ConditionalAdvancement.Builder#advancement(AdvancementHolder)，语义未实现");
        }

        public Builder condition(ICondition condition) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 1.21.1 的 ConditionalAdvancement.Builder#condition，语义未实现");
        }

        public JsonObject build(class_7225.class_7874 ops) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 1.21.1 的 ConditionalAdvancement.Builder#build，语义未实现");
        }
    }

    public static class Adv {

        public class_161 adv() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 1.21.1 的 ConditionalAdvancement.Adv#adv，语义未实现");
        }

        public ICondition condition() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 1.21.1 的 ConditionalAdvancement.Adv#condition，语义未实现");
        }

        public JsonObject json() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 1.21.1 的 ConditionalAdvancement.Adv#json，语义未实现");
        }

        public boolean equals(Object o) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 1.21.1 的 ConditionalAdvancement.Adv#equals，语义未实现");
        }

        public int hashCode() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 1.21.1 的 ConditionalAdvancement.Adv#hashCode，语义未实现");
        }

        public String toString() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                    + " 1.21.1 的 ConditionalAdvancement.Adv#toString，语义未实现");
        }
    }
}
