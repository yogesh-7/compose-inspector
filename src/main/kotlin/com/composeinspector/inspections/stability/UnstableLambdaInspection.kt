package com.composeinspector.inspections.stability

import com.composeinspector.analysis.ComposeDetector
import com.intellij.codeInspection.LocalInspectionTool
import com.intellij.codeInspection.ProblemsHolder
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiElementVisitor
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtLambdaExpression

/**
 * Detects potentially unstable lambda parameters passed to composable functions.
 */
class UnstableLambdaInspection : LocalInspectionTool() {

    override fun buildVisitor(holder: ProblemsHolder, isOnTheFly: Boolean): PsiElementVisitor {
        return object : PsiElementVisitor() {
            override fun visitElement(element: PsiElement) {
                if (element !is KtCallExpression) return
                if (!ComposeDetector.isInsideComposableBody(element)) return

                val calleeName = element.calleeExpression?.text ?: return
                if (calleeName.isEmpty() || !calleeName[0].isUpperCase()) return

                for (arg in element.valueArguments) {
                    val argExpr = arg.getArgumentExpression()
                    if (argExpr is KtLambdaExpression) {
                        val lambdaBody = argExpr.bodyExpression ?: continue
                        val lambdaText = lambdaBody.text

                        if (lambdaText.contains(".value") || lambdaText.contains("mutableState")) {
                            holder.registerProblem(
                                argExpr,
                                "Lambda capturing mutable state passed to $calleeName may cause " +
                                        "unnecessary recompositions. Consider using remember or " +
                                        "rememberUpdatedState for stable references.",
                            )
                        }
                    }
                }
            }
        }
    }

    override fun getGroupDisplayName(): String = "Compose Inspector"
    override fun getShortName(): String = "ComposeUnstableLambdaInspection"
    override fun isEnabledByDefault(): Boolean = true
}
