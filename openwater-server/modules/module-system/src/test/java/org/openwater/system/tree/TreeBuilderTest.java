package org.openwater.system.tree;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * TreeBuilder 四面补测（Task 16 移交）：正常树+兄弟序 / 父集外兜底根 / 自指兜底根 / 环不拒绝 +
 * parentId=null 根语义。算法契约见 TreeBuilder javadoc（R31/R32/R33/R36）。
 */
class TreeBuilderTest {

    /** 测试专用最小节点：id + parentId（Long 可空），children 挂数列表。 */
    private static final class Node {
        final long id;
        final Long parentId;
        final List<Node> children = new ArrayList<>();

        Node(long id, Long parentId) {
            this.id = id;
            this.parentId = parentId;
        }
    }

    private static List<Node> build(List<Node> sorted) {
        return TreeBuilder.build(sorted, n -> n.id, n -> n.parentId,
                (parent, child) -> parent.children.add(child));
    }

    @Test
    @DisplayName("正常构树：兄弟序=入参排序后的全局序（R31/R32 sort 平局语义）")
    void buildsTreePreservingSiblingOrder() {
        List<Node> result = build(List.of(
                new Node(3000L, 0L),
                new Node(3100L, 3000L),
                new Node(3200L, 3000L),
                new Node(3110L, 3100L)));

        assertEquals(1, result.size());
        Node root = result.get(0);
        assertEquals(2, root.children.size());
        assertEquals(3100L, root.children.get(0).id);
        assertEquals(3200L, root.children.get(1).id);
        assertEquals(3110L, root.children.get(0).children.get(0).id);
    }

    @Test
    @DisplayName("父在集外（断链/父被软删过滤）-> 兜底为根，不丢数据（R31/R36）")
    void missingParentFallsBackToRoot() {
        List<Node> result = build(List.of(
                new Node(3000L, 0L),
                new Node(3600L, 9999L)));

        assertEquals(2, result.size());
        assertTrue(result.stream().anyMatch(n -> n.id == 3600L));
    }

    @Test
    @DisplayName("自指(parent==self) -> 兜底为根（R31）")
    void selfParentFallsBackToRoot() {
        List<Node> result = build(List.of(new Node(3000L, 3000L)));

        assertEquals(1, result.size());
        assertEquals(3000L, result.get(0).id);
    }

    @Test
    @DisplayName("环(A↔B) 构建期不拒绝：互挂 children、roots 为空（裁 R33）")
    void cycleAttachsWithoutCrash() {
        List<Node> sorted = List.of(new Node(10L, 11L), new Node(11L, 10L));

        List<Node> result = build(sorted);

        assertEquals(0, result.size());
        Node a = sorted.get(0);
        Node b = sorted.get(1);
        assertSame(b.children.get(0), a);
        assertSame(a.children.get(0), b);
    }

    @Test
    @DisplayName("parentId=null 无父语义 -> 根节点，子级正常挂接")
    void nullParentIdFallsBackToRoot() {
        List<Node> result = build(List.of(new Node(3000L, null), new Node(3100L, 3000L)));

        assertEquals(1, result.size());
        assertEquals(3000L, result.get(0).id);
        assertEquals(3100L, result.get(0).children.get(0).id);
    }
}
