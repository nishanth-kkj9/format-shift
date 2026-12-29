package com.example.core

/**
 * Pure-Kotlin batch target planner enforcing Phase 4 multi-file rules:
 * - Never exposes targets while any item is still probing/pending.
 * - For same-category batches, returns the strict INTERSECTION of eligible target sets.
 * - For mixed categories, groups by category with each category's own intersection (never a union).
 * - Counts excluded unsupported/damaged/unknown items explicitly so they are never hidden silently.
 */
sealed class BatchTargetPlan {
    data object Empty : BatchTargetPlan()

    data class Probing(val probingCount: Int) : BatchTargetPlan()

    data class Homogeneous(
        val category: FileCategory,
        val commonTargets: List<String>,
        val eligibleItemCount: Int,
        val excludedItemCount: Int,
    ) : BatchTargetPlan()

    data class MixedCategories(
        val categoryIntersections: Map<FileCategory, List<String>>,
        val categoryCounts: Map<FileCategory, Int>,
        val excludedItemCount: Int,
    ) : BatchTargetPlan()

    data class NoEligibleItems(
        val excludedItemCount: Int,
        val reason: String,
    ) : BatchTargetPlan()
}

object BatchTargetPlanner {

    fun isItemProbing(item: ConversionItem): Boolean =
        item.state == TaskState.PROBING ||
            item.probeState == FileProbeState.PENDING ||
            item.probeState == FileProbeState.PROBING ||
            item.probeState == FileProbeState.RECOGNIZED

    fun isItemReadyForSelection(item: ConversionItem): Boolean =
        !isItemProbing(item) &&
            item.probeState.allowsTargetSelection &&
            item.state != TaskState.UNSUPPORTED &&
            item.availableTargets.isNotEmpty()

    fun plan(items: List<ConversionItem>): BatchTargetPlan {
        if (items.isEmpty()) return BatchTargetPlan.Empty

        val activeItems = items.filter { it.state != TaskState.COMPLETED }
        if (activeItems.isEmpty()) return BatchTargetPlan.Empty

        val probingCount = activeItems.count { isItemProbing(it) }
        if (probingCount > 0) {
            return BatchTargetPlan.Probing(probingCount)
        }

        val eligibleItems = activeItems.filter { isItemReadyForSelection(it) }
        val excludedCount = activeItems.size - eligibleItems.size
        if (eligibleItems.isEmpty()) {
            return BatchTargetPlan.NoEligibleItems(
                excludedItemCount = excludedCount,
                reason = "No convertible files remain in the queue.",
            )
        }

        val grouped = eligibleItems.groupBy { it.category }
        return if (grouped.size == 1) {
            val (category, catItems) = grouped.entries.first()
            BatchTargetPlan.Homogeneous(
                category = category,
                commonTargets = intersectTargets(catItems),
                eligibleItemCount = catItems.size,
                excludedItemCount = excludedCount,
            )
        } else {
            val orderedKeys = FileCategory.entries.filter { it in grouped }
            val intersections = linkedMapOf<FileCategory, List<String>>()
            val counts = linkedMapOf<FileCategory, Int>()
            orderedKeys.forEach { cat ->
                val catItems = grouped.getValue(cat)
                intersections[cat] = intersectTargets(catItems)
                counts[cat] = catItems.size
            }
            BatchTargetPlan.MixedCategories(
                categoryIntersections = intersections,
                categoryCounts = counts,
                excludedItemCount = excludedCount,
            )
        }
    }

    fun intersectTargets(items: List<ConversionItem>): List<String> {
        if (items.isEmpty()) return emptyList()
        val first = items.first().availableTargets
        if (first.isEmpty()) return emptyList()
        val common = items.drop(1).fold(first.toSet()) { acc, item ->
            acc.intersect(item.availableTargets.toSet())
        }
        return first.filter { it in common }.distinct()
    }
}
