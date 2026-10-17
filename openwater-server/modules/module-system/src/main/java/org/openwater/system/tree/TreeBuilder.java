package org.openwater.system.tree;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Function;

/**
 * 管理端内存构树工具（plan §Task 7 控制者裁定 R31/R32：「新建 MenuBuilder 或 local
 * util/method，复用 TREE 的一套代码但数据来源不同」）。
 *
 * <p>与 {@code PermsLoader.routeTreeOf} 同一套算法（Task 6 已验证的构建口径）：
 * 入参列表<b>必须已按兄弟序（sort 升序）排好</b>——先链后挂的构建方式要求入参有序才能
 * 保持兄弟间的全局相对次序（sort 是全局序非树内序，Task 14 遗嘱③）。挂接规则：
 * 父无法在集内解析（parentId=0 根 / 指向树外断链 / 父已软删被过滤掉）或 父==自身
 * （自指）→ 兜底为根节点，不丢数据；<b>环（A↔B）不在构建期拒绝</b>（裁 R33：
 * 环拒绝是 menu/dept CRUD 校验期职责，构建期仅防断链兜底）。
 */
public final class TreeBuilder {

    private TreeBuilder() {
    }

    /**
     * @param sorted     已按展示顺排好的节点（sort 升序，nullsLast 由调用方定）
     * @param idOf       节点 id 提取
     * @param parentIdOf 节点父 id 提取（根=0，0 不在 id 集内 → 天然成根）
     * @param addChild   父节点挂子节点的动作（写 children 列表）
     */
    public static <ID, V> List<V> build(List<V> sorted,
                                        Function<V, ID> idOf,
                                        Function<V, ID> parentIdOf,
                                        BiConsumer<V, V> addChild) {
        Map<ID, V> byId = new LinkedHashMap<>(Math.max(16, sorted.size() * 2));
        for (V node : sorted) {
            byId.put(idOf.apply(node), node);
        }
        List<V> roots = new ArrayList<>();
        for (V node : sorted) {
            ID parentId = parentIdOf.apply(node);
            V parent = parentId == null ? null : byId.get(parentId);
            if (parent == null || parent == node) {
                roots.add(node);
            } else {
                addChild.accept(parent, node);
            }
        }
        return roots;
    }
}
