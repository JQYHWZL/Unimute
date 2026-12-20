package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.invoke.MethodType;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * 锚点台账的可执行判据：{@link GameEventAnchors} 里每一条「可注入」的原版落点，
 * 都必须在**真实的 1.20.1 intermediary 客户端 jar** 上点得出那个成员与那个描述符。
 *
 * <h2>这条判据补的是什么</h2>
 *
 * <p>锚点写错有两种，症状完全不同：类名写错时注入会「零匹配」并留痕（还能查）；
 * **描述符写错时 Mixin 也会零匹配，但日志里那条与「目标本来就没有这个方法」长得一样**——
 * 于是本可以一次看出来的笔误，会被人读成「原版没有这个锚点，我们接不了」。
 * 这正是本项目反复踩的「查不到 ≠ 不存在」：判据必须能把两者分开，而最省的做法就是
 * 让台账里的每一行都在测试里真解析一次。
 *
 * <p>解析用的是 {@link MethodType#fromMethodDescriptorString}：描述符里少一个 {@code ;}、
 * 少一个 {@code L}、返回类型写成 {@code V} 与 {@code Z} 之差，全都会在这一步炸出来，
 * 而不是留到运行期变成一条「零匹配」。
 */
class GameEventAnchorLedgerTest {

    @Test
    void everyInjectableAnchorExistsWithTheExactDescriptorInTheRealClientJar() throws Exception {
        Map<String, GameEventAnchors.Anchor> rows = GameEventAnchors.rows();
        assertFalse(rows.isEmpty(), "锚点台账一条都没有：那就等于这张表不存在，订阅扫描的缺口理由也不会变具体");

        int checked = 0;
        for (GameEventAnchors.Anchor anchor : rows.values()) {
            if (anchor.kind() == GameEventAnchors.Kind.INJECTABLE) {
                assertAnchorResolves(anchor);
                checked++;
            } else {
                // 挂不上/轮询的那两档也要能自证「理由不是空的」——理由空着就等于没留痕。
                assertFalse(anchor.target().isBlank(),
                        anchor.event() + " 的锚点落点栏是空的：挂不上的行必须写出缺哪个锚点");
                assertFalse(anchor.reason().isBlank(),
                        anchor.event() + " 的理由栏是空的：挂不上的行必须写出为什么挂不上");
            }
        }
        assertTrue(checked >= 4, "可注入行少于 4 条：本轮接上的四条锚点没有全部登记进台账（实际 " + checked + "）");
    }

    @Test
    void anAnchorRowWithAWrongDescriptorIsRejected() {
        // 判据自身能红：把描述符里的返回类型由 Z 改成 V，解析必须失败。
        // 一条只会通过的判据等于没有判据——它迟早会被人改成「随便写都过」。
        boolean rejected = false;
        try {
            resolve("net/minecraft/class_1309#method_5643(Lnet/minecraft/class_1282;F)V");
        } catch (ReflectiveOperationException expected) {
            rejected = true;
        }
        assertTrue(rejected, "把 `LivingEntity#hurt` 的返回类型写成 void 竟然也通过了——"
                + "这条判据没有真的按描述符找成员，它挡不住任何笔误");
    }

    private static void assertAnchorResolves(GameEventAnchors.Anchor anchor) throws Exception {
        assertNotNull(resolve(anchor.target()), anchor.event() + " 的锚点 " + anchor.target() + " 解析不到");
    }

    /** {@code 内部类名#成员名(描述符)} → 那个方法；解析不到就抛。 */
    private static java.lang.reflect.Method resolve(String target) throws ReflectiveOperationException {
        int hash = target.indexOf('#');
        String owner = target.substring(0, hash).replace('/', '.');
        String memberAndDesc = target.substring(hash + 1);
        int paren = memberAndDesc.indexOf('(');
        String name = memberAndDesc.substring(0, paren);
        MethodType type = MethodType.fromMethodDescriptorString(memberAndDesc.substring(paren),
                GameEventAnchorLedgerTest.class.getClassLoader());
        Class<?> ownerType = Class.forName(owner, false, GameEventAnchorLedgerTest.class.getClassLoader());
        java.lang.reflect.Method found = ownerType.getDeclaredMethod(name, type.parameterArray());
        // 反射找方法只看名字与形参，**不看返回类型**；而 Mixin 的 @Inject 是按完整描述符（含返回类型）匹配的。
        // 少了这一句，「把返回类型写成 void」这种笔误在测试里照样过，运行期却零匹配——
        // 那正是这条判据要挡住的东西，所以返回类型必须自己比一次。
        if (found.getReturnType() != type.returnType()) {
            throw new NoSuchMethodException(ownerType.getName() + "#" + name + " 的返回类型是 "
                    + found.getReturnType().getName() + "，台账里写的是 " + type.returnType().getName()
                    + "：Mixin 按完整描述符匹配，写错返回类型就是零匹配");
        }
        return found;
    }
}
