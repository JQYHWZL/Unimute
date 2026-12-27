package net.minecraftforge.network.filters;

import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.tree.ArgumentCommandNode;
import com.mojang.brigadier.tree.CommandNode;
import com.mojang.brigadier.tree.RootCommandNode;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Predicate;

/**
 * 把命令树里参数类型不匹配的节点剪掉（对标 {@code net.minecraftforge:forge:1.20.1-47.4.28} 里同名类，
 * 按反编译源对齐）。
 */
public class CommandTreeCleaner {

    CommandTreeCleaner() {
    }

    public static <S> RootCommandNode<S> cleanArgumentTypes(RootCommandNode<S> root,
            Predicate<ArgumentType<?>> argumentTypeFilter) {
        Predicate<CommandNode<?>> nodeFilter = node -> !(node instanceof ArgumentCommandNode)
                || argumentTypeFilter.test(((ArgumentCommandNode<?, ?>) node).getType());
        return (RootCommandNode<S>) processCommandNode(root, nodeFilter,
                new HashMap<CommandNode<S>, CommandNode<S>>());
    }

    private static <S> CommandNode<S> processCommandNode(CommandNode<S> node, Predicate<CommandNode<?>> nodeFilter,
            Map<CommandNode<S>, CommandNode<S>> newNodes) {
        CommandNode<S> existingNode = newNodes.get(node);
        if (existingNode == null) {
            CommandNode<S> newNode = cloneNode(node, nodeFilter, newNodes);
            newNodes.put(node, newNode);
            node.getChildren().stream()
                    .filter(nodeFilter)
                    .map(child -> processCommandNode(child, nodeFilter, newNodes))
                    .forEach(newNode::addChild);
            return newNode;
        }
        return existingNode;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static <S> CommandNode<S> cloneNode(CommandNode<S> node, Predicate<CommandNode<?>> nodeFilter,
            Map<CommandNode<S>, CommandNode<S>> newNodes) {
        if (node instanceof RootCommandNode) {
            return new RootCommandNode<>();
        }
        ArgumentBuilder builder = node.createBuilder();
        if (node.getRedirect() != null) {
            if (nodeFilter.test(node.getRedirect())) {
                builder.forward(processCommandNode(node.getRedirect(), nodeFilter, newNodes),
                        node.getRedirectModifier(), node.isFork());
            } else {
                builder.redirect(null);
            }
        }
        return builder.build();
    }
}
