package com.llamalad7.mixinextras.versions;

import org.spongepowered.asm.mixin.injection.struct.InjectionInfo;

@SuppressWarnings("unused")
public class MixinVersionImpl_v0_8_7 extends MixinVersionImpl_v0_8_4 {
    @Override
    public int getOrder(InjectionInfo info) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " MixinExtras.getOrder 需要 Mixin 0.8.7 的 InjectionInfo#getOrder；本宿主的 Mixin 垫片是 0.8.5 形态（版本查询答 0.8.5，不会选中本实现）");
    }
}
