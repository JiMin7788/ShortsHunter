package com.shortshunter.app.detect

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo

/**
 * [UiNode] adapter over [AccessibilityNodeInfo]. Properties are read lazily from the wrapped node; nothing is
 * cached or persisted (P2). Instances must not outlive the classification call that created them.
 * Node recycling is not needed: [AccessibilityNodeInfo.recycle] is a no-op on API 33+, and below that unrecycled
 * nodes are simply garbage-collected.
 */
class AccessibilityUiNode(private val node: AccessibilityNodeInfo) : UiNode {
    override val className: String? get() = node.className?.toString()
    override val viewId: String? get() = node.viewIdResourceName
    override val text: String? get() = node.text?.toString()
    override val contentDescription: String? get() = node.contentDescription?.toString()
    override val isVisibleToUser: Boolean get() = node.isVisibleToUser

    override val bounds: Box
        get() {
            val r = Rect()
            node.getBoundsInScreen(r)
            return Box(r.left, r.top, r.right, r.bottom)
        }

    override val childCount: Int get() = node.childCount

    override fun child(index: Int): UiNode? = node.getChild(index)?.let { AccessibilityUiNode(it) }
}
