package com.composeinspector.inspections.complexity

import com.composeinspector.analysis.ComposableAnalyzer
import com.composeinspector.analysis.ComposeDetector
import com.intellij.codeInspection.LocalInspectionTool
import com.intellij.codeInspection.ProblemsHolder
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiElementVisitor
import org.jetbrains.kotlin.psi.KtNamedFunction

class DeepNestingInspection : LocalInspectionTool() {

    companion object {
        const val DEFAULT_MAX_DEPTH = 5
    }

    var maxNestingDepth: Int = DEFAULT_MAX_DEPTH

    override fun buildVisitor(holder: ProblemsHolder, isOnTheFly: Boolean): PsiElementVisitor {
        return object : PsiElementVisitor() {
            override fun visitElement(element: PsiElement) {
                if (element !is KtNamedFunction) return
                if (!ComposeDetector.isComposableFunction(element)) return

                val metrics = ComposableAnalyzer.analyze(element)
                if (metrics.nestingDepth <= maxNestingDepth) return

                val functionName = element.name ?: "anonymous"
                val nameIdentifier = element.nameIdentifier ?: return

                holder.registerProblem(
                    nameIdentifier,
                    "Composable '$functionName' has a nesting depth of " +
                            "${metrics.nestingDepth} (threshold: $maxNestingDepth). " +
                            "Consider extracting nested composables into separate functions."
                )
            }
        }
    }

    override fun getGroupDisplayName(): String = "Compose Inspector"
    override fun getShortName(): String = "ComposeDeepNestingInspection"
    override fun isEnabledByDefault(): Boolean = true
}
