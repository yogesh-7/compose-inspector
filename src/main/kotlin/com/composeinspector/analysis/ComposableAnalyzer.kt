package com.composeinspector.analysis

import com.intellij.psi.PsiElement
import com.intellij.psi.util.PsiTreeUtil
import org.jetbrains.kotlin.psi.*

/**
 * Computes complexity metrics for composable functions.
 */
object ComposableAnalyzer {

    data class ComposableMetrics(
        val lineCount: Int = 0,
        val parameterCount: Int = 0,
        val nestingDepth: Int = 0,
        val rememberCount: Int = 0,
        val sideEffectCount: Int = 0,
        val callbackCount: Int = 0,
        val modifierChainLength: Int = 0,
        val branchCount: Int = 0
    ) {
        /**
         * Weighted complexity score.
         * Green: 0-40, Yellow: 41-70, Red: 71+
         */
        val complexityScore: Int
            get() {
                var score = 0
                score += (lineCount / 10).coerceAtMost(30)           // Up to 30 points
                score += (parameterCount * 3).coerceAtMost(24)       // Up to 24 points
                score += (nestingDepth * 5).coerceAtMost(25)         // Up to 25 points
                score += (rememberCount * 2).coerceAtMost(10)        // Up to 10 points
                score += (sideEffectCount * 4).coerceAtMost(16)      // Up to 16 points
                score += (callbackCount * 2).coerceAtMost(10)        // Up to 10 points
                score += (branchCount * 2).coerceAtMost(10)          // Up to 10 points
                return score
            }

        val complexityLevel: ComplexityLevel
            get() = when {
                complexityScore <= 40 -> ComplexityLevel.GREEN
                complexityScore <= 70 -> ComplexityLevel.YELLOW
                else -> ComplexityLevel.RED
            }
    }

    enum class ComplexityLevel(val label: String, val emoji: String) {
        GREEN("Healthy", "🟢"),
        YELLOW("Moderate", "🟡"),
        RED("Problematic", "🔴")
    }

    /**
     * Analyzes a composable function and returns its metrics.
     */
    fun analyze(function: KtNamedFunction): ComposableMetrics {
        val body = function.bodyBlockExpression ?: return ComposableMetrics()

        return ComposableMetrics(
            lineCount = computeLineCount(function),
            parameterCount = function.valueParameters.size,
            nestingDepth = computeNestingDepth(body),
            rememberCount = countRememberCalls(body),
            sideEffectCount = countSideEffects(body),
            callbackCount = countCallbacks(function),
            modifierChainLength = computeMaxModifierChainLength(body),
            branchCount = countBranches(body)
        )
    }

    private fun computeLineCount(function: KtNamedFunction): Int {
        val text = function.text ?: return 0
        return text.lines().size
    }

    private fun computeNestingDepth(body: KtBlockExpression): Int {
        var maxDepth = 0

        fun walk(element: PsiElement, depth: Int) {
            if (element is KtCallExpression) {
                val name = element.calleeExpression?.text ?: ""
                // Composable calls typically start with uppercase
                if (name.isNotEmpty() && name[0].isUpperCase()) {
                    val newDepth = depth + 1
                    if (newDepth > maxDepth) maxDepth = newDepth
                    // Check lambda arguments for nested composable calls
                    element.lambdaArguments.forEach { lambdaArg ->
                        lambdaArg.getLambdaExpression()?.bodyExpression?.children?.forEach {
                            walk(it, newDepth)
                        }
                    }
                    return
                }
            }
            element.children.forEach { walk(it, depth) }
        }

        body.children.forEach { walk(it, 0) }
        return maxDepth
    }

    private fun countRememberCalls(body: KtBlockExpression): Int {
        return PsiTreeUtil.findChildrenOfType(body, KtCallExpression::class.java)
            .count { ComposeDetector.isStateCall(it) }
    }

    private fun countSideEffects(body: KtBlockExpression): Int {
        return PsiTreeUtil.findChildrenOfType(body, KtCallExpression::class.java)
            .count { ComposeDetector.isSideEffectCall(it) }
    }

    private fun countCallbacks(function: KtNamedFunction): Int {
        return function.valueParameters.count { param ->
            val typeText = param.typeReference?.text ?: ""
            typeText.contains("->") || typeText.startsWith("(")
        }
    }

    private fun computeMaxModifierChainLength(body: KtBlockExpression): Int {
        var maxLen = 0
        PsiTreeUtil.findChildrenOfType(body, KtDotQualifiedExpression::class.java)
            .filter { ComposeDetector.isModifierChain(it) }
            .forEach { expr ->
                val calls = ComposeDetector.getModifierCalls(expr)
                if (calls.size > maxLen) maxLen = calls.size
            }
        return maxLen
    }

    private fun countBranches(body: KtBlockExpression): Int {
        val ifCount = PsiTreeUtil.findChildrenOfType(body, KtIfExpression::class.java).size
        val whenCount = PsiTreeUtil.findChildrenOfType(body, KtWhenExpression::class.java).size
        return ifCount + whenCount
    }

    /**
     * Generates human-readable suggestions based on metrics.
     */
    fun generateSuggestions(metrics: ComposableMetrics): List<String> {
        val suggestions = mutableListOf<String>()

        if (metrics.lineCount > 100) {
            suggestions.add("Consider extracting sub-composables to reduce function length (${metrics.lineCount} lines).")
        }
        if (metrics.parameterCount > 8) {
            suggestions.add("Too many parameters (${metrics.parameterCount}). Consider grouping into a state class.")
        }
        if (metrics.nestingDepth > 5) {
            suggestions.add("Deep nesting detected (depth: ${metrics.nestingDepth}). Extract nested composables.")
        }
        if (metrics.rememberCount > 5) {
            suggestions.add("Many remember calls (${metrics.rememberCount}). Consider a state holder class.")
        }
        if (metrics.sideEffectCount > 3) {
            suggestions.add("Multiple side-effects (${metrics.sideEffectCount}). Review if all are necessary.")
        }
        if (metrics.branchCount > 5) {
            suggestions.add("High branching complexity (${metrics.branchCount}). Consider extracting branches.")
        }

        return suggestions
    }
}
