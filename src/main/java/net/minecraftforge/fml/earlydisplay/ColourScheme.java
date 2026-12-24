package net.minecraftforge.fml.earlydisplay;

/**
 * 早期显示窗口的配色方案（对标 Forge 1.20.1 / 47.4.28 {@code net.minecraftforge.fml.earlydisplay.ColourScheme}）。
 *
 * <p>本文件只写上游嵌套 record {@code ColourScheme.Colour}：RGB 三通道（0..255），
 * {@code redf()/greenf()/bluef()} 是除以 255 的浮点值，{@code packedint(alpha)} 按
 * {@code (alpha<<24)|(blue<<16)|(green<<8)|red} 打包成 ARGB 整数。与上游字节逐条一致。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。
 */
public class ColourScheme {

    /** 上游 {@code ColourScheme.Colour}（record）：RGB 三通道。 */
    public record Colour(int red, int green, int blue) {

        public float redf() {
            return red / 255.0f;
        }

        public float greenf() {
            return green / 255.0f;
        }

        public float bluef() {
            return blue / 255.0f;
        }

        public int packedint(int alpha) {
            return ((alpha & 255) << 24) | ((blue & 255) << 16) | ((green & 255) << 8) | (red & 255);
        }
    }
}
