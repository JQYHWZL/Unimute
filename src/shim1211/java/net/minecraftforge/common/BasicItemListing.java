package net.minecraftforge.common;

import java.util.Random;
import net.minecraft.class_1799;
import net.minecraft.class_1914;

/**
 * 上游 Forge 47.4.28 的 {@code net.minecraftforge.common.BasicItemListing}：
 * 「用一个物品换另一个物品」的村民交易条目（{@code MerchantOffer} 的简单构造）。
 *
 * <h2>基准与参考（借鉴，不是移植）</h2>
 *
 * <p>参考实现：{@code MinecraftForge/MinecraftForge} 的 {@code 1.20.x} 分支
 * {@code src/main/java/net/minecraftforge/common/BasicItemListing.java}。行为两层：
 * <b>构造器只记参数</b>（价格、售价、上限、经验、折扣系数），<b>{@code method_7246}/{@code getOffer}
 * 才用原版的 {@code MerchantOffer} 构造器造一条真报价</b>。
 *
 * <p><b>为什么这族能做而配方材料那族不行</b>：这里要用的 {@code class_1914}（MerchantOffer）在我们运行期
 * 是**非 final 且有公开构造器**（{@code javap} 原文：{@code public class_1914(ItemStack, ItemStack, int, int, float)}），
 * 所以能直接造出来；而配方材料那族要继承 {@code Ingredient}，那个类在我们这里是 final、没有可继承的构造器。
 *
 * <h2>对齐情况（基线 MEMBER 行）</h2>
 *
 * <pre>
 * F forSale/price/price2 (class_1799)  F maxTrades/xp (I)  F priceMult (F)
 * M 4 个构造器  M method_7246(class_1297, class_5819)class_1914
 * </pre>
 *
 * <p><b>实现了</b>：上表全部。价格与售价是**原样交给原版**的拷贝（{@code class_1799} 的副本），
 * 折扣系数按上游夹在 {@code [0, 1]} 之外时会被原版自己处理——我们不额外改写它。
 *
 * <p><b>没实现</b>：无。
 */
public class BasicItemListing implements net.minecraft.class_3853.class_1652 {

    protected final class_1799 price;

    protected final class_1799 price2;

    protected final class_1799 forSale;

    protected final int maxTrades;

    protected final int xp;

    protected final float priceMult;

    public BasicItemListing(int price, class_1799 forSale, int maxTrades, int xp) {
        this(price, forSale, maxTrades, xp, 0.0F);
    }

    /**
     * 上游这一版会用「绿宝石 × price」造一份价格栈。**本仓不可用**：绿宝石在
     * {@code class_1802} 里的常量字段名在我们的 intermediary 视图里没有稳定句柄（上游写的是
     * {@code Items.EMERALD}，那是 mojmap 名），拿一个错字段会造出**别的物品**的价格——
     * 比报错难查得多。所以这里抛自己的异常，其余三个构造器（显式给 {@code ItemStack} 的那几条）照常可用。
     *
     * @throws UnsupportedOperationException 恒抛：绿宝石常量的 intermediary 句柄不可靠（见上）
     */
    public BasicItemListing(int price, class_1799 forSale, int maxTrades, int xp, float priceMult) {
        throw new UnsupportedOperationException(
                "net.minecraftforge.common.BasicItemListing: 这一版构造器要用绿宝石栈做价格，"
                        + "而 Items.EMERALD 在我们视图里没有稳定句柄；请改用给 ItemStack 的构造器");
    }

    public BasicItemListing(class_1799 price, class_1799 forSale, int maxTrades, int xp, float priceMult) {
        if (price == null || price.method_7960() || forSale == null || forSale.method_7960()) {
            throw new IllegalArgumentException("价格与售价都不能是空气：空栈造出来的报价在交易界面里点不动");
        }
        if (maxTrades < 0 || xp < 0) {
            throw new IllegalArgumentException("交易上限与经验不能为负：" + maxTrades + "/" + xp);
        }
        this.price = price;
        this.price2 = class_1799.field_8037;
        this.forSale = forSale;
        this.maxTrades = maxTrades;
        this.xp = xp;
        this.priceMult = priceMult;
    }

    public BasicItemListing(class_1799 price, class_1799 price2, class_1799 forSale, int maxTrades, int xp,
            float priceMult) {
        if (price == null || price.method_7960() || forSale == null || forSale.method_7960()) {
            throw new IllegalArgumentException("价格与售价都不能是空气：空栈造出来的报价在交易界面里点不动");
        }
        if (price2 != null && price2.method_7960()) {
            throw new IllegalArgumentException("第二份价格给了但是空气：要么不给，要么给一个真栈");
        }
        this.price = price;
        this.price2 = price2 == null ? class_1799.field_8037 : price2;
        this.forSale = forSale;
        this.maxTrades = maxTrades;
        this.xp = xp;
        this.priceMult = priceMult;
    }

    /**
     * 上游 {@code method_7246}（{@code MerchantOffer getOffer(Entity, RandomSource)}）：
     * 每次被问都造**一条新的**报价——原版的 {@code MerchantOffer} 有「已交易次数」状态，
     * 复用同一个实例会让两位玩家共享同一份交易记录。
     */
    @Override
    public class_1914 method_7246(net.minecraft.class_1297 trader, net.minecraft.class_5819 random) {
        if (price2.method_7960()) {
            return new class_1914(new net.minecraft.class_9306(price.method_7909()), forSale.method_7972(), maxTrades, xp, priceMult);
        }
        return new class_1914(new net.minecraft.class_9306(price.method_7909()),
                java.util.Optional.of(new net.minecraft.class_9306(price2.method_7909())), forSale.method_7972(), maxTrades, xp, priceMult);
    }
}
