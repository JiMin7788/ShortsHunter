package com.shortshunter.app.detect

/**
 * Pure classifier deciding whether a [UiNode] tree shows a full-screen short-form player
 * (YouTube Shorts / Instagram Reels, or any screen of a whole-app target such as TikTok, D9).
 * Reads view structure only; never retains nodes.
 */
object ShortFormClassifier {
    /** Maximum number of nodes examined per call (root included). */
    const val MAX_NODES = 3000

    /** Maximum depth examined; root is depth 0, nodes deeper than this are never visited. */
    const val MAX_DEPTH = 80

    /**
     * Returns true if the package's rule is [ShortFormRule.wholeApp] (D9: decided without visiting any node),
     * or if a visible node whose `viewId` exactly equals one of the package's marker IDs
     * covers at least `minHeightFraction` of the root height (height test skipped when root height <= 0).
     * Returns false for packages without a rule, or if no match is found within [MAX_NODES] / [MAX_DEPTH].
     */
    fun isShortForm(
        packageName: String,
        root: UiNode,
        rules: Map<String, ShortFormRule> = ShortFormRules.DEFAULT,
    ): Boolean {
        val rule = rules[packageName] ?: return false
        if (rule.wholeApp) return true
        val rootHeight = root.bounds.height
        val minHeight = rule.minHeightFraction * rootHeight

        if (matches(root, rule, rootHeight, minHeight)) return true
        // Iterative pre-order DFS with lazy child fetching: each child() call yields the next node to visit,
        // so child() fetches stay bounded by MAX_NODES. Stacks are locals — dropped on return.
        val nodes = ArrayList<UiNode>()
        val depths = ArrayList<Int>()
        val counts = ArrayList<Int>()
        val nextIndex = ArrayList<Int>()
        nodes.add(root); depths.add(0); counts.add(root.childCount); nextIndex.add(0)
        var visited = 1
        var fetches = 0
        while (nodes.isNotEmpty() && visited < MAX_NODES && fetches < MAX_NODES) {
            val top = nodes.size - 1
            val i = nextIndex[top]
            if (depths[top] >= MAX_DEPTH || i >= counts[top]) {
                nodes.removeAt(top); depths.removeAt(top); counts.removeAt(top); nextIndex.removeAt(top)
                continue
            }
            nextIndex[top] = i + 1
            fetches++
            val child = nodes[top].child(i) ?: continue
            visited++
            if (matches(child, rule, rootHeight, minHeight)) return true
            nodes.add(child); depths.add(depths[top] + 1); counts.add(child.childCount); nextIndex.add(0)
        }
        return false
    }

    private fun matches(node: UiNode, rule: ShortFormRule, rootHeight: Int, minHeight: Float): Boolean {
        val id = node.viewId ?: return false
        if (id !in rule.markerIds || !node.isVisibleToUser) return false
        return rootHeight <= 0 || node.bounds.height >= minHeight
    }
}
