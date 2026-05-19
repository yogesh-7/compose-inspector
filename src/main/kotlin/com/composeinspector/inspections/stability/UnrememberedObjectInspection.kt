package com.composeinspector.inspections.stability

import com.composeinspector.analysis.ComposeDetector
import com.intellij.codeInspection.LocalInspectionTool
import com.intellij.codeInspection.ProblemsHolder
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiElementVisitor
import org.jetbrains.kotlin.psi.KtCallExpression

/**
 * Detects expensive object allocations inside composable bodies
 * that are not wrapped with remember { }.
 */
class UnrememberedObjectInspection : LocalInspectionTool() {

    override fun buildVisitor(holder: ProblemsHolder, isOnTheFly: Boolean): PsiElementVisitor {
        return object : PsiElementVisitor() {
            override fun visitElement(element: PsiElement) {
                if (element !is KtCallExpression) return
                if (!ComposeDetector.isInsideComposableBody(element)) return
                if (!ComposeDetector.isExpensiveConstructor(element)) return
                if (ComposeDetector.isWrappedInRemember(element)) return

                val calleeName = element.calleeExpression?.text ?: return

                holder.registerProblem(
                    element,
                    "Expensive object '$calleeName' created inside composable body without remember { }. " +
                            "This object will be recreated on every recomposition. " +
                            "Wrap with remember { $calleeName(...) }.",
                    WrapWithRememberQuickFix()
                )
            }
        }
    }

    override fun getGroupDisplayName(): String = "Compose Inspector"
    override fun getShortName(): String = "ComposeUnrememberedObjectInspection"
    override fun isEnabledByDefault(): Boolean = true
}
