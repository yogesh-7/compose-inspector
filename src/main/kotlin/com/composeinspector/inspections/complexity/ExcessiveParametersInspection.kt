package com.composeinspector.inspections.complexity

import com.composeinspector.analysis.ComposeDetector
import com.intellij.codeInspection.LocalInspectionTool
import com.intellij.codeInspection.ProblemsHolder
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiElementVisitor
import org.jetbrains.kotlin.psi.KtNamedFunction

class ExcessiveParametersInspection : LocalInspectionTool() {

    companion object {
        const val DEFAULT_MAX_PARAMETERS = 8
    }

    var maxParameters: Int = DEFAULT_MAX_PARAMETERS

    override fun buildVisitor(holder: ProblemsHolder, isOnTheFly: Boolean): PsiElementVisitor {
        return object : PsiElementVisitor() {
            override fun visitElement(element: PsiElement) {
                if (element !is KtNamedFunction) return
                if (!ComposeDetector.isComposableFunction(element)) return

                val paramCount = element.valueParameters.size
                if (paramCount <= maxParameters) return

                val functionName = element.name ?: "anonymous"
                val nameIdentifier = element.nameIdentifier ?: return

                holder.registerProblem(
                    nameIdentifier,
                    "Composable '$functionName' has $paramCount parameters " +
                            "(threshold: $maxParameters). Consider grouping related " +
                            "parameters into a data class or state holder."
                )
            }
        }
    }

    override fun getGroupDisplayName(): String = "Compose Inspector"
    override fun getShortName(): String = "ComposeExcessiveParametersInspection"
    override fun isEnabledByDefault(): Boolean = true
}
