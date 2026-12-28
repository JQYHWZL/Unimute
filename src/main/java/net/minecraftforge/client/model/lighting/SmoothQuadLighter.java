package net.minecraftforge.client.model.lighting;

import dev.unimute.failure.HostCodes;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.class_1920;
import net.minecraft.class_2338;
import net.minecraft.class_2680;
import net.minecraft.class_324;

/**
 * 平滑光照（逐顶点插值，对标 Forge 1.20.1 / 47.4.28 的
 * {@code net.minecraftforge.client.model.lighting.SmoothQuadLighter}）。
 *
 * <p>语料在**构造器**里用它（{@code body}，1 个模组类），所以构造器是真值；
 * 其余成员与 {@link FlatQuadLighter} 一样是缺口（理由见 {@link QuadLighter} 的类注释）。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public class SmoothQuadLighter extends QuadLighter {

    private static final Set<String> REPORTED = ConcurrentHashMap.newKeySet();

    public SmoothQuadLighter(class_324 colors) {
        super(colors);
    }

    @Override
    protected void computeLightingAt(class_1920 level, class_2338 pos, class_2680 state) {
        throw unimplemented("computeLightingAt");
    }

    @Override
    protected float calculateBrightness(float[] position) {
        throw unimplemented("calculateBrightness");
    }

    @Override
    protected int calculateLightmap(float[] position, byte[] normal) {
        throw unimplemented("calculateLightmap");
    }

    private static UnsupportedOperationException unimplemented(String member) {
        String key = "SmoothQuadLighter#" + member;
        if (REPORTED.add(key)) {
            System.out.println(HostCodes.CLIENT_LIGHTING_UNIMPLEMENTED + ": " + key
                    + " —— 本宿主没有 Forge 的光照重算，调用即抛（见 QuadLighter 的类注释）");
        }
        return new UnsupportedOperationException(HostCodes.CLIENT_LIGHTING_UNIMPLEMENTED + ": " + key);
    }
    // ---- 上游公开面补齐（UNIM-393，未实现：调用即抛 SHIM_MEMBER_UNIMPLEMENTED）----

    /** 上游成员 {@code calcLightmap([[[[FFFF)F}；未实现，调用即抛。 */
    protected float calcLightmap(float[][][][] a0, float a1, float a2, float a3) {
        throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.client.model.lighting.SmoothQuadLighter member=calcLightmap capability=stub");
    }
}
