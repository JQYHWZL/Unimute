package net.minecraftforge.common.util;

import com.mojang.authlib.GameProfile;
import java.util.Set;
import net.minecraft.class_1282;
import net.minecraft.class_1657;
import net.minecraft.class_2535;
import net.minecraft.class_2556;
import net.minecraft.class_2561;
import net.minecraft.class_2596;
import net.minecraft.class_2598;
import net.minecraft.class_2709;
import net.minecraft.class_2793;
import net.minecraft.class_2795;
import net.minecraft.class_2797;
import net.minecraft.class_2799;
import net.minecraft.class_2803;
import net.minecraft.class_2805;
import net.minecraft.class_2811;
import net.minecraft.class_2813;
import net.minecraft.class_2815;
import net.minecraft.class_2817;
import net.minecraft.class_2820;
import net.minecraft.class_2822;
import net.minecraft.class_2824;
import net.minecraft.class_2827;
import net.minecraft.class_2828;
import net.minecraft.class_2833;
import net.minecraft.class_2836;
import net.minecraft.class_2838;
import net.minecraft.class_2840;
import net.minecraft.class_2842;
import net.minecraft.class_2846;
import net.minecraft.class_2848;
import net.minecraft.class_2851;
import net.minecraft.class_2853;
import net.minecraft.class_2855;
import net.minecraft.class_2856;
import net.minecraft.class_2859;
import net.minecraft.class_2863;
import net.minecraft.class_2866;
import net.minecraft.class_2868;
import net.minecraft.class_2870;
import net.minecraft.class_2871;
import net.minecraft.class_2873;
import net.minecraft.class_2875;
import net.minecraft.class_2877;
import net.minecraft.class_2879;
import net.minecraft.class_2884;
import net.minecraft.class_2885;
import net.minecraft.class_2886;
import net.minecraft.class_3218;
import net.minecraft.class_3222;
import net.minecraft.class_3244;
import net.minecraft.class_3445;
import net.minecraft.class_3753;
import net.minecraft.class_4210;
import net.minecraft.class_4211;
import net.minecraft.class_5194;
import net.minecraft.class_5427;
import net.minecraft.class_7471;
import net.minecraft.class_7472;
import net.minecraft.class_7640;
import net.minecraft.class_7648;
import net.minecraft.class_7861;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.server.ServerLifecycleHooks;
import org.jetbrains.annotations.Nullable;

/**
 * 假玩家（对标 Forge 47.4.28 {@code net.minecraftforge.common.util.FakePlayer}）。
 *
 * <p>上游做法：继承 {@code ServerPlayer}，把连接换成 {@link FakePlayerNetHandler}（所有上行包一律空实现、
 * 不往客户端发任何东西），从而可以在没有真实网络连接的情况下模拟玩家行为。构造器需要一个
 * {@link class_3218} 与一个 {@link GameProfile}：上游把 {@code level.getServer()} 传给父类，并把
 * {@code connection} 字段换成假处理器。
 *
 * <p>各 override 与上游一致：{@code sendSystemMessage}/{@code awardStat} 空实现（没有客户端）；
 * {@code hurt} 恒 true、{@code isPvpAllowed} 恒 false、{@code die} 空实现（假玩家不该死）、
 * {@code tick} 空实现、{@code handleMovePlayer} 空实现（不处理移动包）、
 * {@code getServer()} 取 {@link ServerLifecycleHooks#getCurrentServer()}。
 */
public class FakePlayer extends class_3222 {

    public FakePlayer(class_3218 level, GameProfile name) {
        super(level.method_8503(), level, name);
        this.field_13987 = new FakePlayerNetHandler(level.method_8503(), this);
    }

    @Override
    public void method_7353(class_2561 message, boolean actionBar) {
        // 上游空实现：假玩家没有客户端可发。
    }

    @Override
    public void method_7342(class_3445<?> stat, int amount) {
        // 上游空实现：假玩家不进统计。
    }

    @Override
    public boolean method_5679(class_1282 source) {
        return true;
    }

    @Override
    public boolean method_7256(class_1657 player) {
        return false;
    }

    @Override
    public void method_6078(class_1282 source) {
        // 上游空实现：假玩家不参与死亡流程。
    }

    @Override
    public void method_5773() {
        // 上游空实现：假玩家不由世界 tick 驱动。
    }

    @Override
    public void method_14213(class_2803 packet) {
        // 上游空实现：不吃移动包。
    }

    @Nullable
    @Override
    public MinecraftServer method_5682() {
        return ServerLifecycleHooks.getCurrentServer();
    }

    /**
     * 上游 {@code FakePlayer.FakePlayerNetHandler}：{@code ServerGamePacketListenerImpl} 的空实现版，
     * 所有 {@code handle*} 上行包处理方法一律空实现、不发任何包。构造时用一条 {@code CLIENTBOUND} 方向的
     * 占位连接（上游同一姿态）。
     */
    private static class FakePlayerNetHandler extends class_3244 {

        private static final class_2535 DUMMY_CONNECTION = new class_2535(class_2598.field_11942);

        public FakePlayerNetHandler(MinecraftServer server, class_3222 player) {
            super(server, DUMMY_CONNECTION, player);
        }

        @Override
        public void method_18784() {
        }

        @Override
        public void method_14372() {
        }

        @Override
        public void method_14367(class_2561 message) {
        }

        @Override
        public void method_12067(class_2851 packet) {
        }

        @Override
        public void method_12078(class_2833 packet) {
        }

        @Override
        public void method_12050(class_2793 packet) {
        }

        @Override
        public void method_12047(class_2853 packet) {
        }

        @Override
        public void method_30303(class_5427 packet) {
        }

        @Override
        public void method_12058(class_2859 packet) {
        }

        @Override
        public void method_12059(class_2805 packet) {
        }

        @Override
        public void method_12077(class_2870 packet) {
        }

        @Override
        public void method_12049(class_2871 packet) {
        }

        @Override
        public void method_12084(class_2838 packet) {
        }

        @Override
        public void method_12060(class_2855 packet) {
        }

        @Override
        public void method_12057(class_2866 packet) {
        }

        @Override
        public void method_12051(class_2875 packet) {
        }

        @Override
        public void method_16383(class_3753 packet) {
        }

        @Override
        public void method_27273(class_5194 packet) {
        }

        @Override
        public void method_12080(class_2863 packet) {
        }

        @Override
        public void method_12053(class_2820 packet) {
        }

        @Override
        public void method_12074(class_2822 packet) {
        }

        @Override
        public void method_12072(class_2795 packet) {
        }

        @Override
        public void method_12063(class_2828 packet) {
        }

        @Override
        public void method_14363(double x, double y, double z, float yaw, float pitch) {
        }

        @Override
        public void method_12066(class_2846 packet) {
        }

        @Override
        public void method_12046(class_2885 packet) {
        }

        @Override
        public void method_12065(class_2886 packet) {
        }

        @Override
        public void method_12073(class_2884 packet) {
        }

        @Override
        public void method_12081(class_2856 packet) {
        }

        @Override
        public void method_12064(class_2836 packet) {
        }

        @Override
        public void method_10839(class_2561 message) {
        }

        @Override
        public void method_14364(class_2596<?> packet) {
        }

        @Override
        public void method_14369(class_2596<?> packet, @Nullable class_7648 sendListener) {
        }

        @Override
        public void method_12056(class_2868 packet) {
        }

        @Override
        public void method_12048(class_2797 packet) {
        }

        @Override
        public void method_12052(class_2879 packet) {
        }

        @Override
        public void method_12045(class_2848 packet) {
        }

        @Override
        public void method_12062(class_2824 packet) {
        }

        @Override
        public void method_12068(class_2799 packet) {
        }

        @Override
        public void method_12054(class_2815 packet) {
        }

        @Override
        public void method_12076(class_2813 packet) {
        }

        @Override
        public void method_12061(class_2840 packet) {
        }

        @Override
        public void method_12055(class_2811 packet) {
        }

        @Override
        public void method_12070(class_2873 packet) {
        }

        @Override
        public void method_12071(class_2877 packet) {
        }

        @Override
        public void method_12082(class_2827 packet) {
        }

        @Override
        public void method_12083(class_2842 packet) {
        }

        @Override
        public void method_12069(class_2803 packet) {
        }

        @Override
        public void method_12075(class_2817 packet) {
        }

        @Override
        public void method_19475(class_4210 packet) {
        }

        @Override
        public void method_19476(class_4211 packet) {
        }

        @Override
        public void method_14360(double x, double y, double z, float yaw, float pitch, Set<class_2709> relativeSet) {
        }

        @Override
        public void method_41255(int sequence) {
        }

        @Override
        public void method_43667(class_7472 packet) {
        }

        @Override
        public void method_44898(class_7640 packet) {
        }

        @Override
        public void method_44897(class_7471 message) {
        }

        @Override
        public void method_45170(class_7471 message, class_2556.class_7602 boundChatType) {
        }

        @Override
        public void method_45168(class_2561 content, class_2556.class_7602 boundChatType) {
        }

        @Override
        public void method_46367(class_7861 packet) {
        }
    }
}
