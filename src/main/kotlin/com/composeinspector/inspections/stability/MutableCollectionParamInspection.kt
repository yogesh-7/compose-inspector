package com.composeinspector.inspections.stability

import com.composeinspector.analysis.ComposeDetector
import com.intellij.codeInspection.LocalInspectionTool
import com.intellij.codeInspection.ProblemsHolder
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiElementVisitor
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtNamedFunction

/**
 * Detects mutable collections passed as arguments to composable functions.
 */
class MutableCollectionParamInspection : LocalInspectionTool() {

    override fun buildVisitor(holder: ProblemsHolder, isOnTheFly: Boolean): PsiElementVisitor {
        return object : PsiElementVisitor() {
            override fun visitElement(element: PsiElement) {
                when (element) {
                    is KtCallExpression -> checkCallExpression(element, holder)
                    is KtNamedFunction -> checkFunctionParams(element, holder)
                }
            }
        }
    }

    private fun checkCallExpression(expression: KtCallExpression, holder: ProblemsHolder) {
        if (!ComposeDetector.isInsideComposableBody(expression)) return

        if (ComposeDetector.isMutableCollectionFactory(expression)) {
            holder.registerProblem(
                expression,
                "Passing mutable collections may cause unstable recompositions. " +
                        "Use immutable collections (listOf, persistentListOf) instead.",
                ReplaceWithImmutableCollectionQuickFix()
            )
        }
    }

    private fun checkFunctionParams(function: KtNamedFunction, holder: ProblemsHolder) {
        if (!ComposeDetector.isComposableFunction(function)) return

        for (param in function.valueParameters) {
            val typeText = param.typeReference?.text ?: continue
            if (ComposeDetector.isMutableCollectionType(typeText)) {
                holder.registerProblem(
                    param.typeReference!!,
                    "Composable parameter '${param.name}' uses mutable collection type '$typeText'. " +
                            "This makes the parameter unstable. Use immutable types (List, Set, Map) instead.",
                )
            }
        }
    }

    override fun getGroupDisplayName(): String = "Compose Inspector"
    override fun getShortName(): String = "ComposeMutableCollectionParamInspection"
    override fun isEnabledByDefault(): Boolean = true
}
