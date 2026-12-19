package dev.unimute.host;

import dev.unimute.inject.InjectionEngine;
import dev.unimute.ir.UmIr;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.TreeMap;

/**
 * 三条判据的正例/反例：**每次只改一个变量**，其余输入逐字相同。
 *
 * <p>为什么不用「通过率」当证据：一个判据的正反两例必须能各自单独失败，
 * 否则「改了之后数字变好」无法区分是判据生效还是输入变了。这里每一条都是同一份输入换一个布尔/一个键。
 *
 * <pre>
 * java -cp &lt;out&gt; dev.unimute.host.SelfCheck
 * </pre>
 */
public final class InjectionCriteriaSelfCheck {

    private static int failures = 0;

    public static void main(String[] args) {
        modClassSinkIsTheOnlyVariable();
        orderKeyIsTheOnlyVariable();
        pluginGateHasBothDirections();
        ordinalDefaultsToEveryMatch();
        zeroEffectStillLeavesALedgerRow();
        ledgerClosingRejectsEvidenceFreeApplied();
        if (failures > 0) {
            System.out.println("SELFCHECK FAILED " + failures);
            System.exit(1);
        }
        System.out.println("SELFCHECK OK");
    }

    /** D1：目标类归模组时，装载口的有无是唯一变量。 */
    private static void modClassSinkIsTheOnlyVariable() {
        Map<String, byte[]> host = new TreeMap<>();
        Map<String, byte[]> mod = new TreeMap<>();
        Map<String, byte[]> stubs = new TreeMap<>();
        InjectionComboFixtures.Row row = new InjectionComboFixtures.Row(1, "self",
                "me/jellysquid/mods/sodium/client/target/Target",
                "method_1(Lnet/minecraft/class_1;)V",
                List.of(new InjectionComboFixtures.Spec("me/jellysquid/mods/sodium/mixin/TargetMixin", "Inject",
                        "method_1(Lnet/minecraft/class_1;)V", "HEAD", "", null)));
        mod.put(row.targetClass(), InjectionComboFixtures.targetBytes(row, stubs));
        host.putAll(stubs);
        List<InjectionEngine.MixinSource> mixins = oneMixin(row, true);
        InjectionEngine.Outcome withoutSink = InjectionEngine.apply(mixins,
                new InjectionEngine.Targets(host, mod, null).withModClassSink(false));
        InjectionEngine.Outcome withSink = InjectionEngine.apply(mixins,
                new InjectionEngine.Targets(host, mod, null).withModClassSink(true));
        int appliedWithout = withoutSink.of(InjectionEngine.Status.APPLIED).size();
        int refusedWithout = withoutSink.of(InjectionEngine.Status.REFUSED).size();
        String code = withoutSink.of(InjectionEngine.Status.REFUSED).isEmpty()
                ? ""
                : withoutSink.of(InjectionEngine.Status.REFUSED).get(0).code();
        check("D1 无装载口：不许 APPLIED", appliedWithout == 0);
        check("D1 无装载口：必须 REFUSED", refusedWithout == 1);
        check("D1 无装载口：码是 MIXIN_TARGET_MOD_CLASS_UNSINKED",
                "MIXIN_TARGET_MOD_CLASS_UNSINKED".equals(code));
        check("D1 有装载口：同一输入必须 APPLIED", withSink.of(InjectionEngine.Status.APPLIED).size() == 1);
        check("D1 有装载口：不许有 REFUSED", withSink.of(InjectionEngine.Status.REFUSED).isEmpty());
    }

    /** D3：两个 mixin 打同一落点，全序键的有无是唯一变量。 */
    private static void orderKeyIsTheOnlyVariable() {
        Map<String, byte[]> host = new TreeMap<>();
        Map<String, byte[]> mod = new TreeMap<>();
        Map<String, byte[]> stubs = new TreeMap<>();
        InjectionComboFixtures.Row row = new InjectionComboFixtures.Row(2, "self",
                "net/minecraft/class_999",
                "method_2(Lnet/minecraft/class_1;)V",
                List.of(new InjectionComboFixtures.Spec("net/irisshaders/iris/mixin/A", "Inject",
                                "method_2(Lnet/minecraft/class_1;)V", "HEAD", "", null),
                        new InjectionComboFixtures.Spec("net/irisshaders/iris/mixin/B", "Inject",
                                "method_2(Lnet/minecraft/class_1;)V", "HEAD", "", null)));
        host.put(row.targetClass(), InjectionComboFixtures.targetBytes(row, stubs));
        host.putAll(stubs);
        List<InjectionEngine.MixinSource> known = new ArrayList<>();
        List<InjectionEngine.MixinSource> unknown = new ArrayList<>();
        for (int index = 0; index < row.specs().size(); index++) {
            InjectionComboFixtures.Spec spec = row.specs().get(index);
            byte[] bytes = InjectionComboFixtures.mixinBytes(row, row.specs().get(index).mixin(), spec);
            String name = InjectionComboFixtures.dotted(row.specs().get(index).mixin());
            known.add(new InjectionEngine.MixinSource(name, bytes, 0, true, new InjectionEngine.Ordering(
                    OptionalInt.of(UmIr.MixinConfig.DEFAULT_PRIORITY), OptionalInt.of(index), Map.of())));
            unknown.add(new InjectionEngine.MixinSource(name, bytes, 0, true, InjectionEngine.Ordering.unknown()));
        }
        InjectionEngine.Outcome withKey = InjectionEngine.apply(known, new InjectionEngine.Targets(host, mod, null));
        InjectionEngine.Outcome withoutKey = InjectionEngine.apply(unknown,
                new InjectionEngine.Targets(host, mod, null));
        check("D3 有全序键：两条同落点都落地", withKey.of(InjectionEngine.Status.APPLIED).size() == 2);
        check("D3 有全序键：不出现见证", withKey.of(InjectionEngine.Status.REFUSED).isEmpty());
        check("D3 缺全序键：两条都不落地", withoutKey.of(InjectionEngine.Status.APPLIED).isEmpty());
        check("D3 缺全序键：两条带码 MIXIN_ORDER_KEY_UNRESOLVED 的见证",
                withoutKey.of(InjectionEngine.Status.REFUSED).size() == 2
                        && withoutKey.of(InjectionEngine.Status.REFUSED).stream()
                                .allMatch(entry -> "MIXIN_ORDER_KEY_UNRESOLVED".equals(entry.code())));
    }

    /** D2：声明了 plugin 的配置整份不应用；没声明的一条不少。 */
    private static void pluginGateHasBothDirections() {
        UmIr.Origin origin = new UmIr.Origin("fabric", "self", "/self");
        UmIr.MixinClass mixin = new UmIr.MixinClass("net/irisshaders/iris/mixin/A", "A.class",
                UmIr.Side.CLIENT, List.of(), origin, false, List.of(), List.of(), List.of(), (Integer) null);
        UmIr.MixinConfig gated = new UmIr.MixinConfig("mixins.iris.compat.sodium.json",
                "mixins.iris.compat.sodium.json", "net.irisshaders.iris.mixin", true, 1, List.of(), List.of(mixin),
                origin, 1000, 1000, "net.irisshaders.iris.compat.sodium.IrisSodiumCompatMixinPlugin");
        UmIr.MixinConfig plain = new UmIr.MixinConfig("mixins.iris.json", "mixins.iris.json",
                "net.irisshaders.iris.mixin", true, 1, List.of(), List.of(mixin), origin, 1000, 1000);
        check("D2 声明 plugin：必须给出否定理由", InjectionWiring.pluginGateReason(gated).isPresent());
        check("D2 没声明 plugin：不许给否定理由", InjectionWiring.pluginGateReason(plain).isEmpty());
        check("D2 否定理由点名插件类",
                InjectionWiring.pluginGateReason(gated)
                        .map(reason -> reason.contains("IrisSodiumCompatMixinPlugin"))
                        .orElse(false));
    }


    /**
     * 上游 {@code @At} 的 {@code ordinal} 缺省是 -1 = **全部匹配、全部注入**（Mixin 0.8.5
     * {@code InjectionPoint#find} 的语义），不是「取第一条」。
     *
     * <p>这条断言钉的是「我们的缺省别悄悄变成只注入一处」：方法体里两处相同调用，不写 ordinal 时必须
     * 两处都改（字节里能看到两次处理器调用）；写了 {@code ordinal = 1} 时才只改第二处。
     */
    private static void ordinalDefaultsToEveryMatch() {
        Map<String, byte[]> host = new TreeMap<>();
        host.put("net/minecraft/class_888", twoCallsTarget());
        List<InjectionEngine.MixinSource> every = List.of(new InjectionEngine.MixinSource(
                "dev.unimute.replay.EveryMatchMixin", ordinalMixin(null), 0, true,
                new InjectionEngine.Ordering(OptionalInt.of(1000), OptionalInt.of(0), Map.of())));
        List<InjectionEngine.MixinSource> second = List.of(new InjectionEngine.MixinSource(
                "dev.unimute.replay.EveryMatchMixin", ordinalMixin(Integer.valueOf(1)), 0, true,
                new InjectionEngine.Ordering(OptionalInt.of(1000), OptionalInt.of(1), Map.of())));
        InjectionEngine.Outcome all = InjectionEngine.apply(every, new InjectionEngine.Targets(host, Map.of(), null));
        InjectionEngine.Outcome one = InjectionEngine.apply(second,
                new InjectionEngine.Targets(host, Map.of(), null));
        check("ordinal 缺省：两处相同调用都要注入", handlerCalls(all, "net/minecraft/class_888") == 2);
        check("ordinal=1：只改第二处", handlerCalls(one, "net/minecraft/class_888") == 1);
    }

    /**
     * 「零作用」也不许无声：落点一处都没匹配时，台账里必须有一行（拒绝或跳过），
     * 不许用「没有异常」代替事实。
     */
    private static void zeroEffectStillLeavesALedgerRow() {
        Map<String, byte[]> host = new TreeMap<>();
        host.put("net/minecraft/class_777", oneCallTarget());
        List<InjectionEngine.MixinSource> mixins = List.of(new InjectionEngine.MixinSource(
                "dev.unimute.replay.AbsentAnchorMixin", absentAnchorMixin(), 1, true,
                new InjectionEngine.Ordering(OptionalInt.of(1000), OptionalInt.of(0), Map.of())));
        // 逐份入口：只有它读每份配置自己的 defaultRequire（兼容入口按上游缺省 0，那正是「不要求」）。
        InjectionEngine.Outcome outcome = InjectionEngine.applyPerSource(mixins,
                new InjectionEngine.Targets(host, Map.of(), null));
        for (InjectionEngine.LedgerEntry entry : outcome.ledger()) {
            System.out.println("ZERO ledger " + entry.status() + " code=" + entry.code() + " | " + entry.detail());
        }
        check("零匹配且 require=1：台账必须有一行拒绝",
                outcome.ledger().size() >= 1 && !outcome.of(InjectionEngine.Status.REFUSED).isEmpty());
        check("零匹配且 require=1：不许出现 APPLIED", outcome.of(InjectionEngine.Status.APPLIED).isEmpty());
    }

    /** 目标方法体里两处相同的静态调用。 */
    private static byte[] twoCallsTarget() {
        org.objectweb.asm.ClassWriter writer = new org.objectweb.asm.ClassWriter(
                org.objectweb.asm.ClassWriter.COMPUTE_MAXS);
        writer.visit(org.objectweb.asm.Opcodes.V17, org.objectweb.asm.Opcodes.ACC_PUBLIC,
                "net/minecraft/class_888", null, "java/lang/Object", null);
        org.objectweb.asm.MethodVisitor method = writer.visitMethod(
                org.objectweb.asm.Opcodes.ACC_PUBLIC | org.objectweb.asm.Opcodes.ACC_STATIC, "m", "()V", null, null);
        method.visitCode();
        for (int index = 0; index < 2; index++) {
            method.visitMethodInsn(org.objectweb.asm.Opcodes.INVOKESTATIC, "java/lang/System",
                    "currentTimeMillis", "()J", false);
            method.visitInsn(org.objectweb.asm.Opcodes.POP2);
        }
        method.visitInsn(org.objectweb.asm.Opcodes.RETURN);
        method.visitMaxs(0, 0);
        method.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static byte[] oneCallTarget() {
        org.objectweb.asm.ClassWriter writer = new org.objectweb.asm.ClassWriter(
                org.objectweb.asm.ClassWriter.COMPUTE_MAXS);
        writer.visit(org.objectweb.asm.Opcodes.V17, org.objectweb.asm.Opcodes.ACC_PUBLIC,
                "net/minecraft/class_777", null, "java/lang/Object", null);
        org.objectweb.asm.MethodVisitor method = writer.visitMethod(
                org.objectweb.asm.Opcodes.ACC_PUBLIC | org.objectweb.asm.Opcodes.ACC_STATIC, "m", "()V", null, null);
        method.visitCode();
        method.visitMethodInsn(org.objectweb.asm.Opcodes.INVOKESTATIC, "java/lang/System",
                "nanoTime", "()J", false);
        method.visitInsn(org.objectweb.asm.Opcodes.POP2);
        method.visitInsn(org.objectweb.asm.Opcodes.RETURN);
        method.visitMaxs(0, 0);
        method.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static byte[] ordinalMixin(Integer ordinal) {
        return injectMixin("net/minecraft/class_888", "dev/unimute/replay/EveryMatchMixin", "m()V",
                "INVOKE", "Ljava/lang/System;currentTimeMillis()J", ordinal);
    }

    private static byte[] absentAnchorMixin() {
        return injectMixin("net/minecraft/class_777", "dev/unimute/replay/AbsentAnchorMixin", "m()V",
                "INVOKE", "Ljava/lang/System;currentTimeMillis()J", null);
    }

    private static byte[] injectMixin(String target, String mixin, String selector, String atKind, String atTarget,
            Integer ordinal) {
        org.objectweb.asm.ClassWriter writer = new org.objectweb.asm.ClassWriter(
                org.objectweb.asm.ClassWriter.COMPUTE_MAXS);
        writer.visit(org.objectweb.asm.Opcodes.V17, org.objectweb.asm.Opcodes.ACC_PUBLIC, mixin, null,
                "java/lang/Object", null);
        org.objectweb.asm.AnnotationVisitor mixinAnnotation =
                writer.visitAnnotation("Lorg/spongepowered/asm/mixin/Mixin;", false);
        org.objectweb.asm.AnnotationVisitor targets = mixinAnnotation.visitArray("value");
        targets.visit(null, org.objectweb.asm.Type.getType("L" + target + ";"));
        targets.visitEnd();
        mixinAnnotation.visitEnd();
        org.objectweb.asm.MethodVisitor handler = writer.visitMethod(
                org.objectweb.asm.Opcodes.ACC_PUBLIC | org.objectweb.asm.Opcodes.ACC_STATIC, "handler",
                "()V", null, null);
        handler.visitCode();
        handler.visitInsn(org.objectweb.asm.Opcodes.RETURN);
        handler.visitMaxs(0, 0);
        handler.visitEnd();
        org.objectweb.asm.AnnotationVisitor inject = handler.visitAnnotation(
                "Lorg/spongepowered/asm/mixin/injection/Inject;", true);
        org.objectweb.asm.AnnotationVisitor methods = inject.visitArray("method");
        methods.visit(null, selector);
        methods.visitEnd();
        org.objectweb.asm.AnnotationVisitor ats = inject.visitArray("at");
        org.objectweb.asm.AnnotationVisitor at =
                ats.visitAnnotation(null, "Lorg/spongepowered/asm/mixin/injection/At;");
        at.visit("value", atKind);
        at.visit("target", atTarget);
        if (ordinal != null) {
            at.visit("ordinal", ordinal);
        }
        at.visitEnd();
        ats.visitEnd();
        inject.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /** 改写后的字节里处理器被调了几次。 */
    private static int handlerCalls(InjectionEngine.Outcome outcome, String internal) {
        byte[] bytes = outcome.transformedClasses().get(internal);
        if (bytes == null) {
            return 0;
        }
        int[] count = {0};
        new org.objectweb.asm.ClassReader(bytes).accept(new org.objectweb.asm.ClassVisitor(
                org.objectweb.asm.Opcodes.ASM9) {
            @Override
            public org.objectweb.asm.MethodVisitor visitMethod(int access, String name, String descriptor,
                    String signature, String[] exceptions) {
                return new org.objectweb.asm.MethodVisitor(org.objectweb.asm.Opcodes.ASM9) {
                    @Override
                    public void visitMethodInsn(int opcode, String owner, String calledName, String calledDescriptor,
                            boolean isInterface) {
                        if (calledName != null && calledName.contains("handler")) {
                            count[0]++;
                        }
                    }
                };
            }
        }, 0);
        return count[0];
    }


    /**
     * 台账关账校验：APPLIED 行必须带得出落点事实（或作为别名指向一个真的 APPLIED 的主副本）。
     *
     * <p>正例：一条正常 APPLIED（有 site）与一条 alias（主副本在 APPLIED 集合里）都不许误报；
     * 反例：① APPLIED 且 site 为空；② alias 指向一个不在集合里的主副本。两种都必须抛。
     */
    private static void ledgerClosingRejectsEvidenceFreeApplied() {
        InjectionEngine.LedgerEntry good = new InjectionEngine.LedgerEntry(
                "a.Mixin", "Inject", "INJECT", "net/minecraft/class_1", "m()V", "HEAD", "",
                InjectionEngine.Status.APPLIED, "", "sites=1", "");
        InjectionEngine.LedgerEntry alias = new InjectionEngine.LedgerEntry(
                "b.Mixin", "Inject", "INJECT", "net/minecraft/class_1", "m()V", "HEAD", "",
                InjectionEngine.Status.APPLIED, "", "alias->a.Mixin#handler primary=net/minecraft/class_1#m()V",
                "");
        boolean compliantOk = passesClosing(List.of(good, alias));
        check("关账校验：正常 APPLIED + 合规 alias 不误报", compliantOk);

        InjectionEngine.LedgerEntry noSite = new InjectionEngine.LedgerEntry(
                "c.Mixin", "Inject", "INJECT", "net/minecraft/class_1", "m()V", "HEAD", "",
                InjectionEngine.Status.APPLIED, "", "", "");
        check("关账校验：APPLIED 而没有 site 必须失败", !passesClosing(List.of(noSite)));

        InjectionEngine.LedgerEntry orphanAlias = new InjectionEngine.LedgerEntry(
                "d.Mixin", "Inject", "INJECT", "net/minecraft/class_2", "n()V", "HEAD", "",
                InjectionEngine.Status.APPLIED, "", "alias->a.Mixin#handler primary=net/minecraft/class_9#n()V", "");
        check("关账校验：alias 的主副本不在 APPLIED 集合里必须失败",
                !passesClosing(List.of(good, orphanAlias)));
    }

    private static boolean passesClosing(List<InjectionEngine.LedgerEntry> ledger) {
        try {
            InjectionEngine.checkAppliedRowsCarryEvidence(ledger);
            return true;
        } catch (IllegalStateException refused) {
            return false;
        }
    }

    private static List<InjectionEngine.MixinSource> oneMixin(InjectionComboFixtures.Row row, boolean withOrdering) {
        List<InjectionEngine.MixinSource> mixins = new ArrayList<>();
        for (int index = 0; index < row.specs().size(); index++) {
            InjectionComboFixtures.Spec spec = row.specs().get(index);
            String name = spec.mixin() + "$Self" + index;
            byte[] bytes = InjectionComboFixtures.mixinBytes(row, name, spec);
            mixins.add(new InjectionEngine.MixinSource(InjectionComboFixtures.dotted(name), bytes, 0, true,
                    withOrdering
                            ? new InjectionEngine.Ordering(OptionalInt.of(1000), OptionalInt.of(index), Map.of())
                            : InjectionEngine.Ordering.unknown()));
        }
        return mixins;
    }

    private static void check(String label, boolean ok) {
        System.out.println((ok ? "PASS " : "FAIL ") + label);
        if (!ok) {
            failures++;
        }
    }
}
