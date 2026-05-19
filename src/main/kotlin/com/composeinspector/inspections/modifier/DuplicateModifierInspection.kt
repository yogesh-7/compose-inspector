package com.composeinspector.inspections.modifier

import com.composeinspector.analysis.ComposeDetector
import com.composeinspector.analysis.ModifierChainAnalyzer
import com.intellij.codeInspection.LocalInspectionTool
import com.intellij.codeInspection.ProblemsHolder
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiElementVisitor
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression

/**
 * Detects duplicate consecutive modifiers in Compose modifier chains.
 *
 * Example: .padding(16.dp).padding(8.dp)
 */
class DuplicateModifierInspection : LocalInspectionTool() {

    override fun buildVisitor(holder: ProblemsHolder, isOnTheFly: Boolean): PsiElementVisitor {
        return object : PsiElementVisitor() {
            override fun visitElement(element: PsiElement) {
                if (element !is KtDotQualifiedExpression) return
                if (element.parent is KtDotQualifiedExpression) return
                if (!ComposeDetector.isModifierChain(element)) return

                val modifierCalls = ComposeDetector.getModifierCalls(element)
                if (modifierCalls.size < 2) return

                val smells = ModifierChainAnalyzer.checkDuplicates(modifierCalls)
                for (smell in smells) {
                    holder.registerProblem(
                        smell.element,
                        smell.message,
                        RemoveDuplicateModifierQuickFix()
                    )
                }
            }
        }
    }

    override fun getGroupDisplayName(): String = "Compose Inspector"
    override fun getShortName(): String = "ComposeDuplicateModifierInspection"
    override fun isEnabledByDefault(): Boolean = true
}
