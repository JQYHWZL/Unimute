package org.spongepowered.asm.service;

/**
 * 上游 Mixin 0.8.5 的 {@code org.spongepowered.asm.service.MixinServiceAbstract}：
 * 各平台 {@code IMixinService} 实现的公共基类（持有重入锁、初始 phase 等）。
 *
 * <h2>为什么是抽象类且不带实现</h2>
 *
 * <p>语料对它是**类型引用**（制品里的 mixin 服务实现的父类），没有成员调用。
 * 上游本类实现了 {@code IMixinService} 的一长串方法；我们把声明留给实现方，
 * **不在这里写空体**——空体等于「Mixin 以为拿到了一个可用的服务，而每一条都什么也没做」。
 *
 * <p>对齐：{@code public abstract class MixinServiceAbstract implements IMixinService}（0.8.5），
 * 构造器 {@code protected}（上游同样只给子类用）。
 */
public abstract class MixinServiceAbstract implements IMixinService {

    protected MixinServiceAbstract() {
    }
}
