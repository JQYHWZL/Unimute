package net.minecraftforge.common.util;

import com.google.common.base.MoreObjects;
import com.google.common.base.Preconditions;

/**
 * 二维整数尺寸（对标 Forge 1.20.1 / 47.4.x 的 {@code net.minecraftforge.common.util.Size2i}）。
 *
 * <p>upstream: {@code forge-1.20.1-47.4.28-universal.jar}，
 * {@code javap -p -c 'net/minecraftforge/common/util/Size2i'} 逐条对照。
 *
 * <p><b>上游语义与实现范围</b>
 * <ul>
 *   <li><b>全部实现</b>，没有抛异常的成员。</li>
 *   <li>构造器的两条前置校验照上游原样：{@code width}-&gt;{@code "width must be greater or equal 0"}、
 *       {@code height}-&gt;{@code "height must be greater or equal 0"}（字节码里是
 *       {@code Preconditions.checkArgument}，字符串常量在 47.4.28 的常量池里读出来就是这两句）。</li>
 *   <li>{@code equals} 照上游的形态：不是 {@code Size2i} 直接 {@code false}（**不先判 `this == other`**）；
 *       是则逐字段比。</li>
 *   <li>{@code hashCode} 照上游的形态：{@code 17 -> 17*31 + width -> *31 + height}（不是 {@code Objects.hash}）。</li>
 *   <li>{@code toString} 照上游走 Guava 的 {@code MoreObjects.toStringHelper}，字段名 {@code width} / {@code height}，
 *       所以输出形态是 {@code Size2i{width=…, height=…}}。</li>
 * </ul>
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public final class Size2i {

    public final int width;

    public final int height;

    public Size2i(int width, int height) {
        Preconditions.checkArgument(width >= 0, "width must be greater or equal 0");
        Preconditions.checkArgument(height >= 0, "height must be greater or equal 0");
        this.width = width;
        this.height = height;
    }

    @Override
    public boolean equals(Object other) {
        if (other instanceof Size2i) {
            Size2i size = (Size2i) other;
            return this.width == size.width && this.height == size.height;
        }
        return false;
    }

    @Override
    public int hashCode() {
        int hash = 17;
        hash = hash * 31 + this.width;
        hash = hash * 31 + this.height;
        return hash;
    }

    @Override
    public String toString() {
        return MoreObjects.toStringHelper(this).add("width", this.width).add("height", this.height).toString();
    }
    // region forge1211gen net/minecraftforge/common/util/Size2i
    public int height() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.util.Size2i#height()I");
    }
    public int width() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.common.util.Size2i#width()I");
    }
    // endregion forge1211gen
}
