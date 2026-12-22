package net.minecraftforge.common.util;

import java.util.AbstractList;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * 上游 Forge 47.4.28 的 {@code net.minecraftforge.common.util.ConcatenatedListView}：
 * 把若干列表**按顺序串成一个只读视图**（不复制元素、不重新分配）。
 *
 * <h2>上游形状（{@code forge-1.20.1-47.4.28-universal.jar} 的字节，本仓复现过）</h2>
 *
 * <pre>
 * public final class ConcatenatedListView&lt;T&gt; extends AbstractList&lt;T&gt;   (access=33, implements List)
 *   public static &lt;T&gt; ConcatenatedListView&lt;T&gt; of(List&lt;T&gt;...)        access=137 (public static varargs)
 *   public static &lt;T&gt; List&lt;T&gt; of(List&lt;List&lt;T&gt;&gt;)                       access=9   (public static)
 *   private ConcatenatedListView(List&lt;List&lt;T&gt;&gt;)                        access=2
 *   size/isEmpty/contains/get/indexOf/lastIndexOf/iterator/spliterator/toArray/
 *   containsAll/add/addAll/remove/removeAll/retainAll/clear/listIterator/subList   access=1
 * </pre>
 *
 * <p><b>语义</b>：只读视图——读操作按「列表顺序、元素顺序」拼接；写操作按上游拒绝（{@code UnsupportedOperationException}，
 * 由 {@link AbstractList} 的默认实现给出，与上游效果一致：上游那几个方法体同样是拒绝）。
 * <b>不复制</b>：内层列表后续改动会反映到这个视图上（上游同样是视图语义，调用方据此避免每次渲染重建一份大列表）。
 *
 * <p><b>空输入</b>：零个内层列表 → 空视图（{@code size()==0}），这是合法输入；{@code null} 元素在构造期拒绝
 * （上游对 null 的后果是遍历时的 NPE，这里提前到构造期，且消息点名是哪一位）。
 */
public final class ConcatenatedListView<T> extends AbstractList<T> {

    private final List<List<T>> lists;

    private final int[] offsets;

    private final int size;

    private ConcatenatedListView(List<List<T>> lists) {
        Objects.requireNonNull(lists, "lists");
        List<List<T>> copies = new ArrayList<>(lists.size());
        int[] offsets = new int[lists.size() + 1];
        int total = 0;
        for (int index = 0; index < lists.size(); index++) {
            List<T> inner = lists.get(index);
            if (inner == null) {
                throw new IllegalArgumentException("第 " + index + " 个列表为 null：拼接视图的每一段都必须是一张真表"
                        + "（null 会在遍历时变成 NPE，与「没有元素」分不开）");
            }
            copies.add(inner);
            offsets[index] = total;
            total = Math.addExact(total, inner.size());
        }
        offsets[lists.size()] = total;
        this.lists = List.copyOf(copies);
        this.offsets = offsets;
        this.size = total;
    }

    /** 上游：把每个内层列表拼成一个只读列表（返回类型就是本类，便于链式再拼）。 */
    @SafeVarargs
    public static <T> ConcatenatedListView<T> of(List<T>... lists) {
        Objects.requireNonNull(lists, "lists");
        return new ConcatenatedListView<>(List.of(lists));
    }

    /** 上游：内层列表的列表版本（元素类型为 {@code List<T>} 时用它，避免可变参数与泛型擦除打架）。 */
    public static <T> List<T> of(List<List<T>> lists) {
        return new ConcatenatedListView<>(lists);
    }

    @Override
    public int size() {
        return size;
    }

    @Override
    public boolean isEmpty() {
        return size == 0;
    }

    @Override
    public T get(int index) {
        if (index < 0 || index >= size) {
            throw new IndexOutOfBoundsException("index=" + index + " size=" + size);
        }
        int segment = segmentOf(index);
        return lists.get(segment).get(index - offsets[segment]);
    }

    /** 二分找「第 index 个元素落在哪一段」：段数多时也不逐个走（上游是顺序走，语义相同、复杂度不同）。 */
    private int segmentOf(int index) {
        int low = 0;
        int high = lists.size() - 1;
        while (low < high) {
            int middle = (low + high + 1) >>> 1;
            if (offsets[middle] <= index) {
                low = middle;
            } else {
                high = middle - 1;
            }
        }
        return low;
    }

    @Override
    public int indexOf(Object element) {
        for (int segment = 0; segment < lists.size(); segment++) {
            int found = lists.get(segment).indexOf(element);
            if (found >= 0) {
                return offsets[segment] + found;
            }
        }
        return -1;
    }

    @Override
    public int lastIndexOf(Object element) {
        for (int segment = lists.size() - 1; segment >= 0; segment--) {
            int found = lists.get(segment).lastIndexOf(element);
            if (found >= 0) {
                return offsets[segment] + found;
            }
        }
        return -1;
    }

    @Override
    public boolean contains(Object element) {
        return indexOf(element) >= 0;
    }

    /** 拼接后的顺序迭代器：按段走，段内用各自列表的迭代器（不复制元素）。 */
    @Override
    public Iterator<T> iterator() {
        return new Iterator<>() {
            private int segment = 0;
            private Iterator<T> current = lists.isEmpty() ? List.<T>of().iterator() : lists.get(0).iterator();

            @Override
            public boolean hasNext() {
                while (!current.hasNext()) {
                    if (segment + 1 >= lists.size()) {
                        return false;
                    }
                    segment++;
                    current = lists.get(segment).iterator();
                }
                return true;
            }

            @Override
            public T next() {
                if (!hasNext()) {
                    throw new NoSuchElementException("拼接视图已到末尾（段数 " + lists.size() + "）");
                }
                return current.next();
            }
        };
    }

    /** 上游：把若干个「取集合」的供应者拼起来（{@code Collection} 视角，只读）。 */
    @SafeVarargs
    static <T> Collection<T> concatenate(Supplier<? extends Collection<T>>... suppliers) {
        Objects.requireNonNull(suppliers, "suppliers");
        List<List<T>> segments = new ArrayList<>(suppliers.length);
        for (Supplier<? extends Collection<T>> supplier : suppliers) {
            Collection<T> segment = supplier.get();
            if (segment == null) {
                throw new IllegalArgumentException("拼接来源之一返回了 null：拼接视图的每一段都必须是一张真表");
            }
            segments.add(List.copyOf(segment));
        }
        return new ConcatenatedListView<>(segments);
    }
}
