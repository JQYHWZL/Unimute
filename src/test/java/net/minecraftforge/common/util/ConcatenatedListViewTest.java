package net.minecraftforge.common.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * {@code ConcatenatedListView}：按段拼接的**只读视图**，两个方向都钉。
 *
 * <p>上游语义（本条的依据）：拼接后的下标 = 前几段长度之和 + 段内下标；写操作拒绝；
 * 空输入是合法输入（空视图）；内层列表为 {@code null} 在构造期就点名（不是遍历时 NPE）。
 *
 * <p>为什么两向都断言：只钉「读得到」会让「其实复制了一份」活下来（视图语义是上游的关键——渲染每帧重建
 * 大列表就是为了不复制）；只钉「写会被拒」会让「读取顺序错了」活下来。
 */
class ConcatenatedListViewTest {

    @Test
    void readsAcrossSegmentsInOrder() {
        List<String> first = new ArrayList<>(List.of("a", "b"));
        List<String> second = new ArrayList<>(List.of("c"));
        List<String> third = new ArrayList<>(List.of("d", "e", "f"));

        List<String> view = ConcatenatedListView.of(List.of(first, second, third));

        assertEquals(6, view.size());
        assertEquals(List.of("a", "b", "c", "d", "e", "f"), List.copyOf(view));
        assertEquals("c", view.get(2), "第三段的第一个元素在下标 2（前两段 2+1）");
        assertEquals("f", view.get(5));
        assertThrows(IndexOutOfBoundsException.class, () -> view.get(6));
        assertThrows(IndexOutOfBoundsException.class, () -> view.get(-1));
        assertEquals(4, view.indexOf("e"));
        assertEquals(4, view.lastIndexOf("e"));
        assertEquals(-1, view.indexOf("zzz"));
    }

    @Test
    void isAViewNotACopy() {
        List<String> first = new ArrayList<>(List.of("a"));
        List<String> second = new ArrayList<>(List.of("b"));
        List<String> view = ConcatenatedListView.of(List.of(first, second));

        second.add("b2");
        assertEquals(3, view.size(), "内层列表变了，视图必须跟着变——复制一份会让上游的「不复制」失效");
        assertEquals("b2", view.get(2));
    }

    @Test
    void writesAreRefused() {
        List<String> view = ConcatenatedListView.of(List.of(List.of("a")));
        assertThrows(UnsupportedOperationException.class, () -> view.add("x"));
        assertThrows(UnsupportedOperationException.class, () -> view.remove(0));
        assertThrows(UnsupportedOperationException.class, view::clear);
    }

    @Test
    void emptyInputIsAnEmptyViewAndNullSegmentIsNamedEarly() {
        List<String> empty = ConcatenatedListView.of(List.of());
        assertTrue(empty.isEmpty());
        assertEquals(0, empty.size());
        assertFalse(empty.iterator().hasNext());

        List<List<String>> withNull = new ArrayList<>();
        withNull.add(List.of("a"));
        withNull.add(null);
        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> ConcatenatedListView.of(withNull));
        assertTrue(failure.getMessage().contains("第 1 个列表"), failure.getMessage());
    }

    @Test
    void varargsFactoryReturnsTheTypedView() {
        List<String> view = ConcatenatedListView.of(List.of("a"), List.of("b", "c"));
        assertEquals(List.of("a", "b", "c"), List.copyOf(view));
    }
}
