package com.composeinspector.inspections.modifier

import com.intellij.codeInspection.LocalQuickFix
import com.intellij.codeInspection.ProblemDescriptor
import com.intellij.openapi.project.Project
import com.intellij.psi.util.PsiTreeUtil
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression
import org.jetbrains.kotlin.psi.KtPsiFactory

/**
 * Quick fix that reorders two modifier calls in a chain.
 */
class ReorderModifierQuickFix(
    private val description: String = "Reorder modifiers"
) : LocalQuickFix {

    override fun getName(): String = description
    override fun getFamilyName(): String = "Compose Inspector"

    override fun applyFix(project: Project, descriptor: ProblemDescriptor) {
        val element = descriptor.psiElement as? KtCallExpression ?: return
        val dotExpr = element.parent as? KtDotQualifiedExpression ?: return

        // Find the top-level modifier chain
        var topChain: KtDotQualifiedExpression = dotExpr
        while (topChain.parent is KtDotQualifiedExpression) {
            topChain = topChain.parent as KtDotQualifiedExpression
        }

        // Collect all modifier segments and their text
        val segments = mutableListOf<String>()
        collectSegments(topChain, segments)

        // Find the problematic element and its related element
        val problemText = element.text
        val problemIndex = segments.indexOfFirst { it.contains(problemText) }
        if (problemIndex == -1) return

        // Simple swap: move the problem element one position earlier
        if (problemIndex > 0) {
            val temp = segments[problemIndex]
            segments[problemIndex] = segments[problemIndex - 1]
            segments[problemIndex - 1] = temp
        }

        // Rebuild the modifier chain
        val factory = KtPsiFactory(project)
        val newText = "Modifier." + segments.joinToString(".")
        val newExpr = factory.createExpression(newText)
        topChain.replace(newExpr)
    }

    private fun collectSegments(expr: KtDotQualifiedExpression, segments: MutableList<String>) {
        val receiver = expr.receiverExpression
        if (receiver is KtDotQualifiedExpression) {
            collectSegments(receiver, segments)
        }
        val selector = expr.selectorExpression
        if (selector != null) {
            segments.add(selector.text)
        }
    }
}

/**
 * Quick fix that removes a duplicate modifier call from the chain.
 */
class RemoveDuplicateModifierQuickFix : LocalQuickFix {

    override fun getName(): String = "Remove duplicate modifier"
    override fun getFamilyName(): String = "Compose Inspector"

    override fun applyFix(project: Project, descriptor: ProblemDescriptor) {
        val element = descriptor.psiElement as? KtCallExpression ?: return
        val dotExpr = element.parent as? KtDotQualifiedExpression ?: return

        // Replace the dot-qualified expression with just its receiver
        val receiver = dotExpr.receiverExpression
        dotExpr.replace(receiver)
    }
}

/**
 * Quick fix that removes a conflicting modifier call from the chain.
 */
class RemoveConflictingModifierQuickFix : LocalQuickFix {

    override fun getName(): String = "Remove conflicting modifier"
    override fun getFamilyName(): String = "Compose Inspector"

    override fun applyFix(project: Project, descriptor: ProblemDescriptor) {
        val element = descriptor.psiElement as? KtCallExpression ?: return
        val dotExpr = element.parent as? KtDotQualifiedExpression ?: return

        // Replace the dot-qualified expression with just its receiver
        val receiver = dotExpr.receiverExpression
        dotExpr.replace(receiver)
    }
}
