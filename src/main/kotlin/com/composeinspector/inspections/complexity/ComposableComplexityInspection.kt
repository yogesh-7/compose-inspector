package com.composeinspector.inspections.complexity

import com.composeinspector.analysis.ComposableAnalyzer
import com.composeinspector.analysis.ComposeDetector
import com.intellij.codeInspection.LocalInspectionTool
import com.intellij.codeInspection.ProblemsHolder
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiElementVisitor
import org.jetbrains.kotlin.psi.KtNamedFunction

class ComposableComplexityInspection : LocalInspectionTool() {

    override fun buildVisitor(holder: ProblemsHolder, isOnTheFly: Boolean): PsiElementVisitor {
        return object : PsiElementVisitor() {
            override fun visitElement(element: PsiElement) {
                if (element !is KtNamedFunction) return
                if (!ComposeDetector.isComposableFunction(element)) return

                val metrics = ComposableAnalyzer.analyze(element)
                val level = metrics.complexityLevel
                if (level == ComposableAnalyzer.ComplexityLevel.GREEN) return

                val functionName = element.name ?: "anonymous"
                val suggestions = ComposableAnalyzer.generateSuggestions(metrics)
                val suggestionText = if (suggestions.isNotEmpty()) {
                    "\n\nSuggestions:\n" + suggestions.joinToString("\n") { "• $it" }
                } else ""

                val severity = when (level) {
                    ComposableAnalyzer.ComplexityLevel.RED -> com.intellij.codeInspection.ProblemHighlightType.WARNING
                    ComposableAnalyzer.ComplexityLevel.YELLOW -> com.intellij.codeInspection.ProblemHighlightType.WEAK_WARNING
                    else -> com.intellij.codeInspection.ProblemHighlightType.INFORMATION
                }

                val nameIdentifier = element.nameIdentifier ?: return

                holder.registerProblem(
                    nameIdentifier,
                    "${level.emoji} Composable '$functionName' complexity is ${level.label.uppercase()} " +
                            "(score: ${metrics.complexityScore}/100). " +
                            "Lines: ${metrics.lineCount}, Params: ${metrics.parameterCount}, " +
                            "Nesting: ${metrics.nestingDepth}, Remember: ${metrics.rememberCount}, " +
                            "Side-effects: ${metrics.sideEffectCount}." + suggestionText,
                    severity
                )
            }
        }
    }

    override fun getGroupDisplayName(): String = "Compose Inspector"
    override fun getShortName(): String = "ComposeComposableComplexityInspection"
    override fun isEnabledByDefault(): Boolean = true
}
