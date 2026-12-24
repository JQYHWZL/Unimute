package net.minecraftforge.fml.lowcodemod;

import net.minecraftforge.forgespi.language.IModInfo;
import net.minecraftforge.forgespi.language.IModLanguageProvider;
import net.minecraftforge.forgespi.language.ModFileScanData;

/**
 * 低代码模组（{@code lowcodefml}）的语言提供者（对标 Forge 1.20.1 / 47.4.28
 * {@code net.minecraftforge.fml.lowcodemod.LowCodeModLanguageProvider}）。
 *
 * <p>本文件只写上游嵌套 record {@code LowCodeModTarget}（模组 id → 按反射加载 {@code LowCodeMod} 类）。
 *
 * <p><b>没实现</b>：{@code loadMod}——上游会按 {@code modFile} 找类、调构造器并校验它实现 {@code LowCodeMod}；
 * 这要接 {@link ModFileScanData} 的类表与 {@code IModInfo} 的 modFile 引用，本仓这两条链还没接，
 * 所以按「没实现就带码抛」口径抛 {@code SHIM_MEMBER_UNIMPLEMENTED}，不返回假值。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。
 */
public class LowCodeModLanguageProvider {

    /** 上游 {@code LowCodeModLanguageProvider.LowCodeModTarget}（record）：{@code modId} + 反射加载。 */
    record LowCodeModTarget(String modId) implements IModLanguageProvider.IModLanguageLoader {

        @Override
        public Object loadMod(IModInfo info, ModFileScanData scanData, ModuleLayer gameLayer) {
            throw new UnsupportedOperationException(
                    dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                            + " LowCodeModTarget#loadMod：低代码模组的反射加载链（类表 + modFile）尚未接入");
        }
    }
}
