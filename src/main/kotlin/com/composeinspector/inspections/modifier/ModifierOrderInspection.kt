package com.composeinspector.inspections.modifier

import com.composeinspector.analysis.ComposeDetector
import com.composeinspector.analysis.ModifierChainAnalyzer
import com.intellij.codeInspection.LocalInspectionTool
import com.intellij.codeInspection.ProblemsHolder
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiElementVisitor
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression

/**
 * Detects incorrect modifier ordering in Compose modifier chains.
 *
 * Examples:
 * - background() before clip() → background won't respect rounded corners
 * - clickable() before padding() → click area includes padding
 */
class ModifierOrderInspection : LocalInspectionTool() {

    override fun buildVisitor(holder: ProblemsHolder, isOnTheFly: Boolean): PsiElementVisitor {
        return object : PsiElementVisitor() {
            override fun visitElement(element: PsiElement) {
                if (element !is KtDotQualifiedExpression) return

                // Only process top-level modifier chains (avoid re-processing sub-expressions)
                if (element.parent is KtDotQualifiedExpression) return
                if (!ComposeDetector.isModifierChain(element)) return

                val modifierCalls = ComposeDetector.getModifierCalls(element)
                if (modifierCalls.size < 2) return

                val smells = ModifierChainAnalyzer.checkOrdering(modifierCalls)
                for (smell in smells) {
                    holder.registerProblem(
                        smell.element,
                        smell.message,
                        ReorderModifierQuickFix(smell.fixDescription)
                    )
                }
            }
        }
    }

    override fun getGroupDisplayName(): String = "Compose Inspector"
    override fun getShortName(): String = "ComposeModifierOrderInspection"
    override fun isEnabledByDefault(): Boolean = true
}
