package com.shortshunter.app.detect

/*
 * SHARED CONTRACT — owned by Lead. Agents must not edit this file.
 * Pure Kotlin abstraction over AccessibilityNodeInfo so the classifier (M02)
 * is unit-testable without Android. The Android adapter lives in M07.
 */

data class Box(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width: Int get() = right - left
    val height: Int get() = bottom - top
}

interface UiNode {
    val className: String?
    /** Full resource name, e.g. "com.google.android.youtube:id/reel_recycler". */
    val viewId: String?
    val text: String?
    val contentDescription: String?
    val isVisibleToUser: Boolean
    val bounds: Box
    val childCount: Int
    fun child(index: Int): UiNode?
}
