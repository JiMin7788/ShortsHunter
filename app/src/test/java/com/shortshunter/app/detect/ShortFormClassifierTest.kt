package com.shortshunter.app.detect

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShortFormClassifierTest {

    private class FakeNode(
        override val viewId: String? = null,
        override val isVisibleToUser: Boolean = true,
        override val bounds: Box = Box(0, 0, 1080, 2400),
        val children: MutableList<UiNode> = mutableListOf(),
    ) : UiNode {
        override val className: String? = "android.view.View"
        override val text: String? = null
        override val contentDescription: String? = null
        var childCalls = 0
        override val childCount: Int get() = children.size
        override fun child(index: Int): UiNode? { childCalls++; return children.getOrNull(index) }
    }

    private val full = Box(0, 0, 1080, 2400)
    private val ytMarker = "com.google.android.youtube:id/reel_recycler"
    private val igMarker = "com.instagram.android:id/clips_viewer_view_pager"

    private fun root(vararg kids: UiNode, bounds: Box = full) = FakeNode(bounds = bounds, children = kids.toMutableList())

    /** Builds a chain of [depth] filler levels below root ending in [leaf]; leaf ends up at depth [depth]. */
    private fun chain(depth: Int, leaf: UiNode): FakeNode {
        var current: UiNode = leaf
        repeat(depth - 1) { current = FakeNode(children = mutableListOf(current)) }
        return FakeNode(children = mutableListOf(current))
    }

    @Test fun ac1_fullScreenYouTubeMarker_true() {
        val tree = root(FakeNode(children = mutableListOf(FakeNode(viewId = ytMarker, bounds = Box(0, 100, 1080, 2300)))))
        assertTrue(ShortFormClassifier.isShortForm(ShortFormRules.YOUTUBE, tree))
    }

    @Test fun ac1_allYouTubeMarkers_true() {
        for (id in ShortFormRules.DEFAULT.getValue(ShortFormRules.YOUTUBE).markerIds) {
            assertTrue(id, ShortFormClassifier.isShortForm(ShortFormRules.YOUTUBE, root(FakeNode(viewId = id))))
        }
    }

    @Test fun ac2_fullScreenInstagramMarker_true() {
        val tree = root(FakeNode(), FakeNode(viewId = igMarker))
        assertTrue(ShortFormClassifier.isShortForm(ShortFormRules.INSTAGRAM, tree))
    }

    @Test fun ac2_allInstagramMarkers_true() {
        for (id in ShortFormRules.DEFAULT.getValue(ShortFormRules.INSTAGRAM).markerIds) {
            assertTrue(id, ShortFormClassifier.isShortForm(ShortFormRules.INSTAGRAM, root(FakeNode(viewId = id))))
        }
    }

    @Test fun ac3_smallShortsShelf_false() {
        // 1400 / 2400 = 58% < 60%
        val tree = root(FakeNode(viewId = ytMarker, bounds = Box(0, 500, 1080, 1900)))
        assertFalse(ShortFormClassifier.isShortForm(ShortFormRules.YOUTUBE, tree))
    }

    @Test fun ac3_exactlyThreshold_true() {
        // 1440 / 2400 = exactly 60%
        val tree = root(FakeNode(viewId = ytMarker, bounds = Box(0, 0, 1080, 1440)))
        assertTrue(ShortFormClassifier.isShortForm(ShortFormRules.YOUTUBE, tree))
    }

    @Test fun heightTestSkipped_whenRootHeightNonPositive() {
        val tree = root(FakeNode(viewId = ytMarker, bounds = Box(0, 0, 10, 10)), bounds = Box(0, 0, 0, 0))
        assertTrue(ShortFormClassifier.isShortForm(ShortFormRules.YOUTUBE, tree))
    }

    @Test fun ac4_markerNotVisible_false() {
        val tree = root(FakeNode(viewId = ytMarker, isVisibleToUser = false))
        assertFalse(ShortFormClassifier.isShortForm(ShortFormRules.YOUTUBE, tree))
    }

    @Test fun ac5_similarButDifferentIds_false() {
        val tree = root(
            FakeNode(viewId = "com.google.android.youtube:id/reel_shelf_item"),
            FakeNode(viewId = "com.google.android.youtube:id/reel_recycler_wrapper"),
            FakeNode(viewId = "reel_recycler"),
            FakeNode(viewId = "com.google.android.youtube:id/REEL_RECYCLER"),
            FakeNode(viewId = null),
        )
        assertFalse(ShortFormClassifier.isShortForm(ShortFormRules.YOUTUBE, tree))
    }

    @Test fun ac6_unknownPackageWithYouTubeMarker_false() {
        val tree = root(FakeNode(viewId = ytMarker))
        assertFalse(ShortFormClassifier.isShortForm("com.example.other", tree))
    }

    @Test fun ac6_instagramPackageWithYouTubeMarker_false() {
        assertFalse(ShortFormClassifier.isShortForm(ShortFormRules.INSTAGRAM, root(FakeNode(viewId = ytMarker))))
    }

    @Test fun ac7_markerAtMaxDepth_true() {
        val tree = chain(ShortFormClassifier.MAX_DEPTH, FakeNode(viewId = ytMarker))
        assertTrue(ShortFormClassifier.isShortForm(ShortFormRules.YOUTUBE, tree))
    }

    @Test fun ac7_markerBelowMaxDepth_false() {
        val leaf = FakeNode(viewId = ytMarker)
        val tree = chain(ShortFormClassifier.MAX_DEPTH + 1, leaf)
        assertFalse(ShortFormClassifier.isShortForm(ShortFormRules.YOUTUBE, tree))
    }

    @Test fun ac7_markerAsLastAllowedNode_true() {
        // root + (MAX_NODES - 2) fillers + marker = MAX_NODES visited
        val kids = MutableList<UiNode>(ShortFormClassifier.MAX_NODES - 2) { FakeNode() }
        kids.add(FakeNode(viewId = ytMarker))
        assertTrue(ShortFormClassifier.isShortForm(ShortFormRules.YOUTUBE, FakeNode(children = kids)))
    }

    @Test fun ac7_markerAfterMaxNodes_false() {
        val kids = MutableList<UiNode>(ShortFormClassifier.MAX_NODES - 1) { FakeNode() }
        kids.add(FakeNode(viewId = ytMarker))
        assertFalse(ShortFormClassifier.isShortForm(ShortFormRules.YOUTUBE, FakeNode(children = kids)))
    }

    @Test fun ac7_boundedWork_noChildFetchBeyondMaxDepth() {
        val deep = FakeNode(viewId = ytMarker)
        val limitNode = FakeNode(children = mutableListOf(deep)) // sits at MAX_DEPTH
        val tree = chain(ShortFormClassifier.MAX_DEPTH, limitNode)
        assertFalse(ShortFormClassifier.isShortForm(ShortFormRules.YOUTUBE, tree))
        assertEquals(0, limitNode.childCalls)
    }

    @Test fun ac8_customRulesHonored() {
        val custom = mapOf("com.example.app" to ShortFormRule(setOf("com.example.app:id/player"), minHeightFraction = 0.3f))
        val tree = root(FakeNode(viewId = "com.example.app:id/player", bounds = Box(0, 0, 1080, 800)))
        assertTrue(ShortFormClassifier.isShortForm("com.example.app", tree, custom))
        // Default YouTube rule is not in custom map
        assertFalse(ShortFormClassifier.isShortForm(ShortFormRules.YOUTUBE, root(FakeNode(viewId = ytMarker)), custom))
        // Default rule would reject 800/2400 height
        assertFalse(ShortFormClassifier.isShortForm("com.example.app", tree))
    }

    @Test fun childFetchesBoundedByMaxNodes_wideTree() {
        val leaves = List(3) { MutableList<UiNode>(2000) { FakeNode() } }
        val mids = leaves.map { FakeNode(children = it) }
        val tree = FakeNode(children = mids.toMutableList<UiNode>())
        assertFalse(ShortFormClassifier.isShortForm(ShortFormRules.YOUTUBE, tree))
        val total = tree.childCalls + mids.sumOf { it.childCalls }
        assertTrue("child() calls = $total", total <= ShortFormClassifier.MAX_NODES)
    }

    @Test fun childFetchesBoundedByMaxNodes_flatWideRoot() {
        val tree = FakeNode(children = MutableList<UiNode>(10_000) { FakeNode() })
        assertFalse(ShortFormClassifier.isShortForm(ShortFormRules.YOUTUBE, tree))
        assertTrue(tree.childCalls <= ShortFormClassifier.MAX_NODES)
    }

    @Test fun nullChildIsSkipped() {
        val parent = object : UiNode {
            override val className: String? = null
            override val viewId: String? = null
            override val text: String? = null
            override val contentDescription: String? = null
            override val isVisibleToUser = true
            override val bounds = full
            override val childCount = 2
            override fun child(index: Int): UiNode? = if (index == 0) null else FakeNode(viewId = ytMarker)
        }
        assertTrue(ShortFormClassifier.isShortForm(ShortFormRules.YOUTUBE, parent))
    }
}
