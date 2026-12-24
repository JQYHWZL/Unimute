package dev.unimute.coexist;

import java.util.Map;

/**
 * 进入同一间房的**同一份输入**：同一批制品 / 同一份声明数据。
 *
 * <p>房间里的每个加载器变体收到的是同一个实例（{@link CoexistRoom#sharedInput()}），
 * 不是各给一份副本——「一份输入他们都能接收到」要能被 {@code ==} 直接证明。
 */
public record RoomInput(String id, Map<String, String> declarations) {

    public RoomInput {
        id = CoexistKeys.requireText(id, "roomInput.id");
        declarations = Map.copyOf(declarations);
    }

    /** 取一条声明；缺键是调用方写错了，显式抛出而不是静默返回空串。 */
    public String declaration(String key) {
        String value = declarations.get(key);
        if (value == null) {
            throw new IllegalArgumentException("房间输入 " + id + " 没有声明键：" + key);
        }
        return value;
    }
}
