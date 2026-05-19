package com.composeinspector.analysis

import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtExpression

/**
 * Analyzes modifier chains for ordering, conflict, and duplication problems.
 */
object ModifierChainAnalyzer {

    private val ORDERING_RULES: Map<String, OrderingRule> = mapOf(
        "background" to OrderingRule(
            modifier = "background",
            shouldComeBefore = "clip",
            shouldComeAfter = emptyList(),
            message = "background() applied before clip() will not respect rounded corners. Move clip() before background()."
        ),
        "clickable" to OrderingRule(
            modifier = "clickable",
            shouldComeBefore = "",
            shouldComeAfter = listOf("padding"),
            message = "clickable() placed after padding() means the padded area won't be clickable. Consider reordering."
        ),
        "shadow" to OrderingRule(
            modifier = "shadow",
            shouldComeBefore = "clip",
            shouldComeAfter = emptyList(),
            message = "shadow() applied after clip() may not render correctly. Move shadow() before clip()."
        ),
        "border" to OrderingRule(
            modifier = "border",
            shouldComeBefore = "",
            shouldComeAfter = listOf("clip"),
            message = "border() applied before clip() may not respect the clip shape."
        )
    )

    private val CONFLICT_RULES: List<ConflictRule> = listOf(
        ConflictRule("fillMaxWidth", "width", "width() is ineffective after fillMaxWidth()."),
        ConflictRule("fillMaxHeight", "height", "height() is ineffective after fillMaxHeight()."),
        ConflictRule("fillMaxSize", "width", "width() is ineffective after fillMaxSize()."),
        ConflictRule("fillMaxSize", "height", "height() is ineffective after fillMaxSize()."),
        ConflictRule("fillMaxSize", "size", "size() is ineffective after fillMaxSize()."),
        ConflictRule("wrapContentWidth", "fillMaxWidth", "fillMaxWidth() conflicts with wrapContentWidth()."),
        ConflictRule("wrapContentHeight", "fillMaxHeight", "fillMaxHeight() conflicts with wrapContentHeight()."),
        ConflictRule("horizontalScroll", "verticalScroll", "Combining horizontalScroll and verticalScroll may cause unexpected behavior.")
    )

    private val DUPLICATE_SUSPICIOUS = setOf(
        "padding", "offset", "size", "width", "height",
        "fillMaxWidth", "fillMaxHeight", "fillMaxSize",
        "background", "clip", "alpha", "rotate", "scale",
        "clickable", "combinedClickable", "selectable"
    )

    fun analyze(modifierCalls: List<ComposeDetector.ModifierCall>): List<ModifierSmell> {
        val smells = mutableListOf<ModifierSmell>()
        smells.addAll(checkOrdering(modifierCalls))
        smells.addAll(checkConflicts(modifierCalls))
        smells.addAll(checkDuplicates(modifierCalls))
        return smells
    }

    fun checkOrdering(modifierCalls: List<ComposeDetector.ModifierCall>): List<ModifierSmell> {
        val smells = mutableListOf<ModifierSmell>()
        val callNames = modifierCalls.map { it.name }

        for ((index, call) in modifierCalls.withIndex()) {
            val rule = ORDERING_RULES[call.name] ?: continue

            if (rule.shouldComeBefore.isNotEmpty()) {
                val requiredIdx = callNames.indexOf(rule.shouldComeBefore)
                if (requiredIdx > index) {
                    smells.add(ModifierSmell(SmellType.INCORRECT_ORDER, rule.message, call.element,
                        modifierCalls[requiredIdx].element, SmellSeverity.WARNING,
                        "Reorder: move ${rule.shouldComeBefore}() before ${call.name}()"))
                }
            }

            for (shouldBeBefore in rule.shouldComeAfter) {
                val beforeIdx = callNames.indexOf(shouldBeBefore)
                if (beforeIdx != -1 && beforeIdx > index) {
                    smells.add(ModifierSmell(SmellType.INCORRECT_ORDER, rule.message,
                        modifierCalls[beforeIdx].element, call.element, SmellSeverity.WARNING,
                        "Reorder: move $shouldBeBefore() before ${call.name}()"))
                }
            }
        }
        return smells
    }

    fun checkConflicts(modifierCalls: List<ComposeDetector.ModifierCall>): List<ModifierSmell> {
        val smells = mutableListOf<ModifierSmell>()
        val callNames = modifierCalls.map { it.name }

        for (rule in CONFLICT_RULES) {
            val idxA = callNames.indexOf(rule.modifierA)
            val idxB = callNames.indexOf(rule.modifierB)
            if (idxA != -1 && idxB != -1) {
                val later = maxOf(idxA, idxB)
                val earlier = minOf(idxA, idxB)
                smells.add(ModifierSmell(SmellType.CONFLICTING, rule.message,
                    modifierCalls[later].element, modifierCalls[earlier].element, SmellSeverity.WARNING,
                    "Remove the ineffective ${modifierCalls[later].name}() modifier"))
            }
        }
        return smells
    }

    fun checkDuplicates(modifierCalls: List<ComposeDetector.ModifierCall>): List<ModifierSmell> {
        val smells = mutableListOf<ModifierSmell>()
        for (i in 1 until modifierCalls.size) {
            val cur = modifierCalls[i]
            val prev = modifierCalls[i - 1]
            if (cur.name == prev.name && cur.name in DUPLICATE_SUSPICIOUS) {
                smells.add(ModifierSmell(SmellType.DUPLICATE,
                    "Multiple consecutive ${cur.name}() modifiers detected. This may be unintentional.",
                    cur.element, prev.element, SmellSeverity.WEAK_WARNING,
                    "Review or merge duplicate ${cur.name}() modifiers"))
            }
        }
        return smells
    }

    data class OrderingRule(val modifier: String, val shouldComeBefore: String,
                            val shouldComeAfter: List<String>, val message: String)
    data class ConflictRule(val modifierA: String, val modifierB: String, val message: String)
    data class ModifierSmell(val type: SmellType, val message: String, val element: KtCallExpression,
                             val relatedElement: KtCallExpression? = null, val severity: SmellSeverity,
                             val fixDescription: String)
    enum class SmellType { INCORRECT_ORDER, CONFLICTING, DUPLICATE, UNREACHABLE, INEFFECTIVE }
    enum class SmellSeverity { WARNING, WEAK_WARNING, ERROR, INFO }
}
