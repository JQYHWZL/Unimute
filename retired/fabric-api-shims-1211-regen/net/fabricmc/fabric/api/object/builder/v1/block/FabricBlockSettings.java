package net.fabricmc.fabric.api.object.builder.v1.block;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.function.Function;
import java.util.function.ToIntFunction;
import net.minecraft.class_1767;
import net.minecraft.class_2248;
import net.minecraft.class_2498;
import net.minecraft.class_2680;
import net.minecraft.class_2766;
import net.minecraft.class_2960;
import net.minecraft.class_3619;
import net.minecraft.class_3620;
import net.minecraft.class_4970;
import net.minecraft.class_7696;

/**
 * 上游 {@code fabric-object-builder-api-v1 11.1.3+1802ada577}（fabric-api 0.92.2+1.20.1）的
 * {@code FabricBlockSettings}：{@code Block.Settings}（{@code class_4970.class_2251}）的 Fabric 版扩展。
 *
 * <p>依据：该 jar 的 {@code javap -p}——48 个公开方法，全部转发到 {@code class_4970.class_2251}
 * 的构造器链；上游靠 accessor mixin 改写原版私有的 {@code collidable} / {@code lootTable} 字段，
 * 这里改用反射写同一个字段（字段名取自 1.20.1 中介字节码）。
 *
 * <p>与上游一致：{@link #drops(class_2960)} 写战利品表 id（{@code field_10666}），
 * {@link #collidable(boolean)} 写 {@code field_10664}；{@link #copyOf(class_4970)} 读方块持有的
 * settings（{@code field_23155}）后再复制构造。
 */
public class FabricBlockSettings extends class_4970.class_2251 {

    protected FabricBlockSettings() {
        super();
    }

    protected FabricBlockSettings(class_4970.class_2251 settings) {
        this();
        copyFrom(settings);
    }

    private void copyFrom(class_4970.class_2251 settings) {
        try {
            for (Field field : class_4970.class_2251.class.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers())) {
                    continue;
                }
                field.setAccessible(true);
                field.set(this, field.get(settings));
            }
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("FabricBlockSettings 复制 class_2251 的设置失败：" + failure, failure);
        }
    }

    private static void writeField(String name, Object target, Object value) {
        try {
            Field field = class_4970.class_2251.class.getDeclaredField(name);
            field.setAccessible(true);
            field.set(target, value);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("FabricBlockSettings 改写 class_2251 字段 " + name + " 失败：" + failure, failure);
        }
    }

    public static FabricBlockSettings create() {
        return new FabricBlockSettings();
    }

    @Deprecated
    public static FabricBlockSettings of() {
        return create();
    }

    public static FabricBlockSettings copyOf(class_4970 block) {
        try {
            Field settingsField = class_4970.class.getDeclaredField("field_23155");
            settingsField.setAccessible(true);
            return new FabricBlockSettings((class_4970.class_2251) settingsField.get(block));
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("FabricBlockSettings 读取方块设置（class_4970#field_23155）失败：" + failure, failure);
        }
    }

    public static FabricBlockSettings copyOf(class_4970.class_2251 settings) {
        return new FabricBlockSettings(settings);
    }

    public FabricBlockSettings noCollision() {
        super.method_9634();
        return this;
    }

    public FabricBlockSettings nonOpaque() {
        super.method_22488();
        return this;
    }

    public FabricBlockSettings slipperiness(float value) {
        super.method_9628(value);
        return this;
    }

    public FabricBlockSettings velocityMultiplier(float value) {
        super.method_23351(value);
        return this;
    }

    public FabricBlockSettings jumpVelocityMultiplier(float value) {
        super.method_23352(value);
        return this;
    }

    public FabricBlockSettings sounds(class_2498 group) {
        super.method_9626(group);
        return this;
    }

    @Deprecated
    public FabricBlockSettings lightLevel(ToIntFunction<class_2680> levelFunction) {
        return luminance(levelFunction);
    }

    public FabricBlockSettings luminance(ToIntFunction<class_2680> luminanceFunction) {
        super.method_9631(luminanceFunction);
        return this;
    }

    public FabricBlockSettings strength(float hardness, float resistance) {
        super.method_9629(hardness, resistance);
        return this;
    }

    public FabricBlockSettings breakInstantly() {
        super.method_9618();
        return this;
    }

    public FabricBlockSettings strength(float strength) {
        super.method_9632(strength);
        return this;
    }

    public FabricBlockSettings ticksRandomly() {
        super.method_9640();
        return this;
    }

    public FabricBlockSettings dynamicBounds() {
        super.method_9624();
        return this;
    }

    public FabricBlockSettings dropsNothing() {
        super.method_42327();
        return this;
    }

    public FabricBlockSettings dropsLike(class_2248 block) {
        super.method_16228(block);
        return this;
    }

    public FabricBlockSettings air() {
        super.method_26250();
        return this;
    }

    public FabricBlockSettings allowsSpawning(class_4970.class_4972<net.minecraft.class_1299<?>> predicate) {
        super.method_26235(predicate);
        return this;
    }

    public FabricBlockSettings solidBlock(class_4970.class_4973 predicate) {
        super.method_26236(predicate);
        return this;
    }

    public FabricBlockSettings suffocates(class_4970.class_4973 predicate) {
        super.method_26243(predicate);
        return this;
    }

    public FabricBlockSettings blockVision(class_4970.class_4973 predicate) {
        super.method_26245(predicate);
        return this;
    }

    public FabricBlockSettings postProcess(class_4970.class_4973 predicate) {
        super.method_26247(predicate);
        return this;
    }

    public FabricBlockSettings emissiveLighting(class_4970.class_4973 predicate) {
        super.method_26249(predicate);
        return this;
    }

    public FabricBlockSettings requiresTool() {
        super.method_29292();
        return this;
    }

    public FabricBlockSettings mapColor(class_3620 color) {
        super.method_31710(color);
        return this;
    }

    public FabricBlockSettings hardness(float hardness) {
        super.method_36557(hardness);
        return this;
    }

    public FabricBlockSettings resistance(float resistance) {
        super.method_36558(resistance);
        return this;
    }

    public FabricBlockSettings offset(class_4970.class_2250 offsetType) {
        super.method_49229(offsetType);
        return this;
    }

    public FabricBlockSettings noBlockBreakParticles() {
        super.method_45477();
        return this;
    }

    public FabricBlockSettings requires(class_7696... features) {
        super.method_45476(features);
        return this;
    }

    public FabricBlockSettings mapColor(Function<class_2680, class_3620> mapColorProvider) {
        super.method_51520(mapColorProvider);
        return this;
    }

    public FabricBlockSettings burnable() {
        super.method_50013();
        return this;
    }

    public FabricBlockSettings liquid() {
        super.method_51177();
        return this;
    }

    public FabricBlockSettings solid() {
        super.method_51369();
        return this;
    }

    public FabricBlockSettings notSolid() {
        super.method_51370();
        return this;
    }

    public FabricBlockSettings pistonBehavior(class_3619 pistonBehavior) {
        super.method_50012(pistonBehavior);
        return this;
    }

    public FabricBlockSettings instrument(class_2766 instrument) {
        super.method_51368(instrument);
        return this;
    }

    public FabricBlockSettings replaceable() {
        super.method_51371();
        return this;
    }

    @Deprecated
    public FabricBlockSettings lightLevel(int lightLevel) {
        luminance(lightLevel);
        return this;
    }

    public FabricBlockSettings luminance(int luminance) {
        luminance(ignored -> luminance);
        return this;
    }

    public FabricBlockSettings drops(class_2960 dropTableId) {
        writeField("field_10666", this, dropTableId);
        return this;
    }

    @Deprecated
    public FabricBlockSettings materialColor(class_3620 color) {
        return mapColor(color);
    }

    @Deprecated
    public FabricBlockSettings materialColor(class_1767 color) {
        return mapColor(color);
    }

    public FabricBlockSettings mapColor(class_1767 color) {
        return mapColor(color.method_7794());
    }

    public FabricBlockSettings collidable(boolean collidable) {
        writeField("field_10664", this, collidable);
        return this;
    }
        public net.fabricmc.fabric.api.object.builder.v1.block.FabricBlockSettings drops(net.minecraft.class_5321 a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.fabric.api.object.builder.v1.block.FabricBlockSettings#drops(Lnet/minecraft/class_5321;)Lnet/fabricmc/fabric/api/object/builder/v1/block/FabricBlockSettings;");
        }
}
