package dev.unimute.testsupport.forge;

/**
 * 夹具：一件最小 Forge 制品的入口点类。
 *
 * <p>只为了让「制品能不能过入口点扫描」这一步通过——{@code ForgeConverter} 在找不到带
 * {@code @net.minecraftforge.fml.common.Mod} 的类时会以 {@code FORGE_ENTRYPOINT_ABSENT} 拒绝，
 * 那会把「版本占位符有没有代入」这条判据挡在后面。
 */
@net.minecraftforge.fml.common.Mod("patchouli")
public final class PatchouliEntrypoint {

    /** Forge 的 @Mod 类必须有一个可调用的构造器：唯一构造器或「无参 + FMLJavaModLoadingContext 两个」。 */
    public PatchouliEntrypoint() {}
}
