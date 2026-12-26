package net.neoforged.neoforge.common.util;

import it.unimi.dsi.fastutil.objects.ObjectLinkedOpenHashSet;
import java.util.ArrayList;
import java.util.List;

/**
 * NeoForge 1.21.1 的 {@code InsertableLinkedOpenCustomHashSet}（创意页签的可插入有序集合）。
 *
 * <p>只实现事件面用到的有序插入操作：{@link #addAfter}、{@link #addBefore}、{@link #addFirst}。
 */
public class InsertableLinkedOpenCustomHashSet<T> extends ObjectLinkedOpenHashSet<T> {

    public InsertableLinkedOpenCustomHashSet() {
        super();
    }

    public void addAfter(T existing, T newEntry) {
        insertAt(existing, newEntry, 1);
    }

    public void addBefore(T existing, T newEntry) {
        insertAt(existing, newEntry, 0);
    }

    public void addFirst(T newEntry) {
        List<T> entries = new ArrayList<>(this);
        clear();
        add(newEntry);
        addAll(entries);
    }

    private void insertAt(T existing, T newEntry, int offset) {
        List<T> entries = new ArrayList<>(this);
        int index = entries.indexOf(existing);
        if (index < 0) {
            add(newEntry);
            return;
        }
        entries.add(index + offset, newEntry);
        clear();
        addAll(entries);
    }
}
