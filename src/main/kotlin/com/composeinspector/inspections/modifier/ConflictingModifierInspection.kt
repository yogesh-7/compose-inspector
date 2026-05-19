package com.composeinspector.inspections.modifier

import com.composeinspector.analysis.ComposeDetector
import com.composeinspector.analysis.ModifierChainAnalyzer
import com.intellij.codeInspection.LocalInspectionTool
import com.intellij.codeInspection.ProblemsHolder
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiElementVisitor
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression

/**
 * Detects conflicting modifier combinations in Compose modifier chains.
 *
 * Example: .fillMaxWidth().width(120.dp) → width becomes ineffective
 */
class ConflictingModifierInspection : LocalInspectionTool() {

    override fun buildVisitor(holder: ProblemsHolder, isOnTheFly: Boolean): PsiElementVisitor {
        return object : PsiElementVisitor() {
            override fun visitElement(element: PsiElement) {
                if (element !is KtDotQualifiedExpression) return
                if (element.parent is KtDotQualifiedExpression) return
                if (!ComposeDetector.isModifierChain(element)) return

                val modifierCalls = ComposeDetector.getModifierCalls(element)
                if (modifierCalls.size < 2) return

                val smells = ModifierChainAnalyzer.checkConflicts(modifierCalls)
                for (smell in smells) {
                    holder.registerProblem(
                        smell.element,
                        smell.message,
                        RemoveConflictingModifierQuickFix()
                    )
                }
            }
        }
    }

    override fun getGroupDisplayName(): String = "Compose Inspector"
    override fun getShortName(): String = "ComposeConflictingModifierInspection"
    override fun isEnabledByDefault(): Boolean = true
}
