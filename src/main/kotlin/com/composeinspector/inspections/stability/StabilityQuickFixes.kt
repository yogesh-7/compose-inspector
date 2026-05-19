package com.composeinspector.inspections.stability

import com.intellij.codeInspection.LocalQuickFix
import com.intellij.codeInspection.ProblemDescriptor
import com.intellij.openapi.project.Project
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtPsiFactory
import org.jetbrains.kotlin.psi.KtProperty

/**
 * Quick fix that wraps an expression with remember { }.
 */
class WrapWithRememberQuickFix : LocalQuickFix {

    override fun getName(): String = "Wrap with remember { }"
    override fun getFamilyName(): String = "Compose Inspector"

    override fun applyFix(project: Project, descriptor: ProblemDescriptor) {
        val element = descriptor.psiElement ?: return
        val factory = KtPsiFactory(project)

        // Check if the expression is assigned to a property
        val property = element.parent as? KtProperty
        if (property != null) {
            // val formatter = SimpleDateFormat(...) → val formatter = remember { SimpleDateFormat(...) }
            val initializer = property.initializer ?: return
            val newExpr = factory.createExpression("remember { ${initializer.text} }")
            initializer.replace(newExpr)
        } else {
            // Standalone expression: wrap it
            val newExpr = factory.createExpression("remember { ${element.text} }")
            element.replace(newExpr)
        }
    }
}

/**
 * Quick fix that replaces a mutable collection factory with its immutable counterpart.
 */
class ReplaceWithImmutableCollectionQuickFix : LocalQuickFix {

    override fun getName(): String = "Replace with immutable collection"
    override fun getFamilyName(): String = "Compose Inspector"

    private val replacements = mapOf(
        "mutableListOf" to "listOf",
        "mutableMapOf" to "mapOf",
        "mutableSetOf" to "setOf",
        "arrayListOf" to "listOf",
        "linkedSetOf" to "setOf",
        "linkedMapOf" to "mapOf",
        "hashSetOf" to "setOf",
        "hashMapOf" to "mapOf"
    )

    override fun applyFix(project: Project, descriptor: ProblemDescriptor) {
        val element = descriptor.psiElement as? KtCallExpression ?: return
        val calleeName = element.calleeExpression?.text ?: return
        val replacement = replacements[calleeName] ?: return

        val factory = KtPsiFactory(project)
        val args = element.valueArgumentList?.text ?: "()"
        val newExpr = factory.createExpression("$replacement$args")
        element.replace(newExpr)
    }
}
