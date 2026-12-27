package net.minecraftforge.accesstransformer;

/**
 * 上游 Forge 47.4.28 的 {@code IdentityNameHandler}：不做任何改写的名字处理器（输入原样返回）。
 */
public class IdentityNameHandler implements INameHandler {

    @Override
    public String translateClassName(String className) {
        return className;
    }

    @Override
    public String translateFieldName(String fieldName) {
        return fieldName;
    }

    @Override
    public String translateMethodName(String methodName) {
        return methodName;
    }

    @Override
    public String toString() {
        return "Identity NameHandler";
    }
}
