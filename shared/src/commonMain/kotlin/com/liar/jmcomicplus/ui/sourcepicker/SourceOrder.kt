package com.liar.jmcomicplus.ui.sourcepicker

/** Ignore obsolete/duplicate IDs and keep newly added sources visible at the end. */
internal fun restoreSourceOrder(registered: List<String>, saved: List<String>): List<String> {
    val known = registered.toHashSet()
    return (saved.filter { it in known } + registered).distinct()
}

/** Move to the target grid slot; slots are read left-to-right, then top-to-bottom. */
internal fun moveSource(order: List<String>, from: String, target: String): List<String> {
    if (from == target) return order
    val oldIndex = order.indexOf(from)
    val newIndex = order.indexOf(target)
    if (oldIndex < 0 || newIndex < 0) return order
    return order.toMutableList().apply { add(newIndex, removeAt(oldIndex)) }
}
