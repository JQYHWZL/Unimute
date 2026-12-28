package net.minecraftforge.common.util;

import java.util.AbstractList;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.List;
import java.util.ListIterator;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Spliterator;
import java.util.Spliterators;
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
 *
 * <p><b>不复制、也不缓存长度</b>：内层列表后续改动**立刻**反映到视图上（{@code size()}/{@code get(i)} 现算段长度）。
 * 曾经在构造期缓存段偏移与总长度，结果是「内层改了两处，视图还报旧长度」——那不是视图而是快照，
 * 而调用方用它正是为了避免每次渲染重建一份大列表（实测由 `isAViewNotACopy` 抓出：期望 3、实得 2）。
 *
 * <p><b>空输入</b>：零个内层列表 → 空视图（{@code size()==0}），这是合法输入；{@code null} 元素在构造期拒绝
 * （上游对 null 的后果是遍历时的 NPE，这里提前到构造期，且消息点名是哪一位）。
 */
public final class ConcatenatedListView<T> extends AbstractList<T> {

    /**
     * 内层列表本身（**不复制**）。
     *
     * <p><b>段长度一律现算</b>：构造期把每段长度缓存下来会让「内层列表改了、视图不跟着变」——
     * 那就不再是视图而是一份快照，而上游要的正是视图（渲染每帧重建大列表就是为了不复制）。
     * 这条是实测抓到的（`isAViewNotACopy`：期望 3、实得 2）。
     */
    private final List<List<T>> lists;

    private ConcatenatedListView(List<List<T>> lists) {
        Objects.requireNonNull(lists, "lists");
        List<List<T>> copies = new ArrayList<>(lists.size());
        for (int index = 0; index < lists.size(); index++) {
            List<T> inner = lists.get(index);
            if (inner == null) {
                throw new IllegalArgumentException("第 " + index + " 个列表为 null：拼接视图的每一段都必须是一张真表"
                        + "（null 会在遍历时变成 NPE，与「没有元素」分不开）");
            }
            copies.add(inner);
        }
        // 只固定「有哪几段」，不固定每段的长度：后者属于内层列表，随时可能变。
        this.lists = java.util.Collections.unmodifiableList(copies);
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
        int total = 0;
        for (List<T> segment : lists) {
            total = Math.addExact(total, segment.size());
        }
        return total;
    }

    @Override
    public boolean isEmpty() {
        for (List<T> segment : lists) {
            if (!segment.isEmpty()) {
                return false;
            }
        }
        return true;
    }

    @Override
    public T get(int index) {
        if (index < 0) {
            throw new IndexOutOfBoundsException("index=" + index);
        }
        // 上游同样是「顺序减掉每段长度」：段长度现算，所以内层变化立刻反映出来。
        int remaining = index;
        for (List<T> segment : lists) {
            int length = segment.size();
            if (remaining < length) {
                return segment.get(remaining);
            }
            remaining -= length;
        }
        throw new IndexOutOfBoundsException("index=" + index + " size=" + size());
    }

    @Override
    public int indexOf(Object element) {
        int base = 0;
        for (List<T> segment : lists) {
            int found = segment.indexOf(element);
            if (found >= 0) {
                return base + found;
            }
            base = Math.addExact(base, segment.size());
        }
        return -1;
    }

    @Override
    public int lastIndexOf(Object element) {
        int base = size();
        for (int position = lists.size() - 1; position >= 0; position--) {
            List<T> segment = lists.get(position);
            base -= segment.size();
            int found = segment.lastIndexOf(element);
            if (found >= 0) {
                return base + found;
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

    @Override
    public void add(int index, T element) {
        throw new UnsupportedOperationException("拼接视图只读：add(int, T)");
    }

    @Override
    public boolean add(T element) {
        throw new UnsupportedOperationException("拼接视图只读：add(T)");
    }

    @Override
    public boolean addAll(int index, Collection<? extends T> elements) {
        throw new UnsupportedOperationException("拼接视图只读：addAll(int, Collection)");
    }

    @Override
    public boolean addAll(Collection<? extends T> elements) {
        throw new UnsupportedOperationException("拼接视图只读：addAll(Collection)");
    }

    @Override
    public void clear() {
        throw new UnsupportedOperationException("拼接视图只读：clear()");
    }

    @Override
    public boolean containsAll(Collection<?> elements) {
        Objects.requireNonNull(elements, "elements");
        java.util.Set<T> all = new java.util.HashSet<>(size());
        for (List<T> segment : lists) {
            all.addAll(segment);
        }
        return all.containsAll(elements);
    }

    @Override
    public ListIterator<T> listIterator() {
        throw new UnsupportedOperationException("拼接视图不提供 ListIterator");
    }

    @Override
    public ListIterator<T> listIterator(int index) {
        throw new UnsupportedOperationException("拼接视图不提供 ListIterator");
    }

    @Override
    public T remove(int index) {
        throw new UnsupportedOperationException("拼接视图只读：remove(int)");
    }

    @Override
    public boolean remove(Object element) {
        throw new UnsupportedOperationException("拼接视图只读：remove(Object)");
    }

    @Override
    public boolean removeAll(Collection<?> elements) {
        throw new UnsupportedOperationException("拼接视图只读：removeAll(Collection)");
    }

    @Override
    public boolean retainAll(Collection<?> elements) {
        throw new UnsupportedOperationException("拼接视图只读：retainAll(Collection)");
    }

    @Override
    public T set(int index, T element) {
        throw new UnsupportedOperationException("拼接视图只读：set(int, T)");
    }

    @Override
    public Spliterator<T> spliterator() {
        return Spliterators.spliterator(iterator(), size(), Spliterator.ORDERED);
    }

    @Override
    public List<T> subList(int fromIndex, int toIndex) {
        throw new UnsupportedOperationException("拼接视图不提供 subList");
    }

    @Override
    public Object[] toArray() {
        return concatenate(ArrayList::new).toArray();
    }

    @Override
    public <T1> T1[] toArray(T1[] array) {
        return concatenate(ArrayList::new).toArray(array);
    }

    /** 上游：把若干个「取集合」的供应者拼起来（{@code Collection} 视角，只读）。 */
    private @SafeVarargs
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
