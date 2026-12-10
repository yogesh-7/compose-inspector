package com.composeinspector.inspections.performance

import com.composeinspector.analysis.ComposePsi
import com.intellij.codeInspection.LocalInspectionTool
import com.intellij.codeInspection.ProblemsHolder
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiElementVisitor
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.KtQualifiedExpression

/**
 * Modifier APIs that android/skills `jetpack-compose-performance` steers away from:
 * - §7: `Modifier.composed { }` → `Modifier.Node` (no per-use subcomposition, node reuse).
 * - layouts §1: `onGloballyPositioned` → `onPlaced` / `onLayoutRectChanged` for local bounds,
 *   `onVisibilityChanged` for viewport tracking.
 */
class LegacyModifierApiInspection : LocalInspectionTool() {

    override fun buildVisitor(holder: ProblemsHolder, isOnTheFly: Boolean): PsiElementVisitor {
        return object : PsiElementVisitor() {
            override fun visitElement(element: PsiElement) {
                if (element !is KtCallExpression) return
                val message = when (ComposePsi.calleeName(element)) {
                    "composed" -> if (isModifierComposed(element)) COMPOSED else return
                    "onGloballyPositioned" -> if (isModifierCall(element)) GLOBALLY_POSITIONED else return
                    else -> return
                }
                holder.registerProblem(element.calleeExpression ?: element, message)
            }
        }
    }

    /** `Modifier.composed { }`, `this.composed { }`, or a bare `composed { }` in a Modifier extension. */
    private fun isModifierComposed(call: KtCallExpression): Boolean {
        if (call.lambdaArguments.isEmpty() && call.valueArguments.isEmpty()) return false
        val qualified = call.parent as? KtQualifiedExpression
        if (qualified != null && qualified.selectorExpression == call) return true
        val function = ComposePsi.enclosingFunction(call) ?: return false
        return function.receiverTypeReference?.text == "Modifier"
    }

    private fun isModifierCall(call: KtCallExpression): Boolean {
        val qualified = call.parent as? KtDotQualifiedExpression
        if (qualified != null && qualified.selectorExpression == call) return true
        val function: KtNamedFunction = ComposePsi.enclosingFunction(call) ?: return false
        return function.receiverTypeReference?.text == "Modifier"
    }

    override fun getGroupDisplayName(): String = "Compose Inspector"
    override fun getShortName(): String = "ComposeLegacyModifierApiInspection"
    override fun isEnabledByDefault(): Boolean = true

    private companion object {
        const val COMPOSED =
            "Modifier.composed subcomposes on every use and can't be reused or skipped. Migrate to " +
                    "a ModifierNodeElement + Modifier.Node."
        const val GLOBALLY_POSITIONED =
            "onGloballyPositioned runs on every global position change. Use Modifier.onPlaced or " +
                    "onLayoutRectChanged for local bounds, or onVisibilityChanged for viewport tracking."
    }
}
