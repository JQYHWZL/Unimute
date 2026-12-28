package dev.unimute.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.apache.logging.log4j.util.Strings;
import org.junit.jupiter.api.Test;

/**
 * log4j 的 {@code Strings} 是纯字符串运算，必须按上游 2.19 语义**真实现**，不能留桩。
 *
 * <p>留桩的代价是实机制品被误判：solmaid 的入口点静态初始化会走到 {@code isEmpty(CharSequence)}，
 * 桩一抛，加载器看到的就是「模组的静态初始化器抛了」——于是记成 {@code MOD_DEFECT}，
 * 玩家去找模组作者，而作者是对的。这里的判据只钉语义，不钉实现。
 */
class StringsSurfaceTest {

    @Test
    void nullIsEmptyButNotBlankAndNeverThrows() {
        assertTrue(Strings.isEmpty(null), "上游：null 算空");
        assertTrue(Strings.isEmpty(""), "上游：空串算空");
        assertFalse(Strings.isEmpty(" "), "上游：空白串不算空（那是 isBlank 的事）");
        assertTrue(Strings.isBlank(null), "上游：null 算空白");
        assertTrue(Strings.isBlank(" \t\n"), "上游：全空白算空白");
        assertFalse(Strings.isBlank(" x "), "上游：含非空白字符不算空白");
    }

    @Test
    void nullPassesThroughThePureStringHelpers() {
        assertEquals("\"null\"", Strings.dquote(null), "上游 2.22.1 直接把参数拼进引号：null 也拼成 \"null\"，不特判");
        assertEquals("'null'", Strings.quote(null), "上游 2.22.1 直接把参数拼进引号：null 也拼成 'null'");
        assertNull(Strings.left(null, 3), "上游：left(null, n) 答 null");
        org.junit.jupiter.api.Assertions.assertThrows(NullPointerException.class,
                () -> Strings.toRootLowerCase(null), "上游 2.22.1 直接调 toLowerCase，null 上 NPE");
        assertNull(Strings.trimToNull("   "), "上游：只含空白时 trimToNull 答 null");
        assertEquals("abc", Strings.concat(null, "abc"), "上游：concat 一边为 null 时答另一边");
        assertEquals("abc", Strings.concat("abc", null), "上游：concat 另一边为 null 时答另一边");
    }

    @Test
    void joinsSplitsAndLeftFollowTheUpstreamShapes() {
        assertEquals("\"x\"", Strings.dquote("x"), "上游：dquote 加双引号");
        assertEquals("'x'", Strings.quote("x"), "上游：quote 加单引号");
        assertEquals("ab", Strings.left("abcdef", 2), "上游：left 取前缀");
        assertEquals("abcdef", Strings.left("abcdef", 99), "上游：长度超出时答原串");
        assertEquals("a|b", Strings.join(java.util.List.of("a", "b"), '|'), "上游：join 按分隔符拼接");
        assertEquals("", Strings.join(java.util.List.of(), '|'), "上游：空集合答空串");
        assertNull(Strings.join((java.util.List<String>) null, '|'), "上游：null 容器答 null");
        assertEquals(2, Strings.splitList(" a , b ").length, "上游：splitList 去空白段");
        assertEquals(0, Strings.splitList(null).length, "上游：splitList(null) 答空数组");
        assertEquals("AAA", Strings.repeat("A", 3), "上游：repeat 重复");
    }
}
