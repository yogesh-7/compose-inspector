package com.composeinspector.inspections.stability

import com.composeinspector.analysis.ComposePsi
import com.intellij.codeInspection.LocalQuickFix
import com.intellij.codeInspection.ProblemDescriptor
import com.intellij.openapi.project.Project
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtExpression
import org.jetbrains.kotlin.psi.KtPsiFactory
import org.jetbrains.kotlin.psi.KtProperty

/**
 * Quick fix that wraps an expression with remember, keyed on every parameter and local the
 * expression reads, so the cached object is rebuilt when an input changes instead of going stale.
 */
class WrapWithRememberQuickFix : LocalQuickFix {

    override fun getName(): String = "Wrap with remember"
    override fun getFamilyName(): String = "Compose Inspector"

    override fun applyFix(project: Project, descriptor: ProblemDescriptor) {
        val element = descriptor.psiElement as? KtExpression ?: return
        val factory = KtPsiFactory(project)

        // val formatter = SimpleDateFormat(...) → val formatter = remember(...) { SimpleDateFormat(...) }
        val target = (element.parent as? KtProperty)?.initializer ?: element
        val function = ComposePsi.enclosingFunction(target)
        val keys = function?.let { ComposePsi.outerNamesReadIn(target, it, includeLocals = true) }.orEmpty()
        val call = if (keys.isEmpty()) "remember" else "remember(${keys.joinToString()})"
        target.replace(factory.createExpression("$call { ${target.text} }"))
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
