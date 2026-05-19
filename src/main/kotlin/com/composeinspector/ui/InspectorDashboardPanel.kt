package com.composeinspector.ui

import com.composeinspector.analysis.ComposableAnalyzer
import com.composeinspector.analysis.ComposeDetector
import com.composeinspector.analysis.ModifierChainAnalyzer
import com.intellij.openapi.application.ReadAction
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.project.Project
import com.intellij.psi.PsiManager
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.ui.JBColor
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBScrollPane
import com.intellij.util.ui.JBUI
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression
import org.jetbrains.kotlin.psi.KtFile
import java.awt.BorderLayout
import java.awt.Component
import java.awt.Font
import javax.swing.*
import javax.swing.tree.DefaultMutableTreeNode
import javax.swing.tree.DefaultTreeCellRenderer
import javax.swing.tree.DefaultTreeModel

/**
 * Dashboard panel for the Compose Smells tool window.
 *
 * Shows a tree view of detected smells grouped by category:
 * - Modifier Issues
 * - Stability Issues
 * - Complexity Issues
 *
 * Includes summary stats and a refresh button.
 */
class InspectorDashboardPanel(private val project: Project) : JPanel(BorderLayout()) {

    private val rootNode = DefaultMutableTreeNode("Compose Smells")
    private val treeModel = DefaultTreeModel(rootNode)
    private val tree = JTree(treeModel)
    private val summaryLabel = JBLabel("Click 'Refresh' to scan the current file.")
    private val refreshButton = JButton("🔄 Refresh")

    init {
        border = JBUI.Borders.empty(8)

        // Header
        val headerPanel = JPanel(BorderLayout()).apply {
            border = JBUI.Borders.emptyBottom(8)

            val titleLabel = JBLabel("Compose Inspector").apply {
                font = font.deriveFont(Font.BOLD, 14f)
            }
            add(titleLabel, BorderLayout.WEST)
            add(refreshButton, BorderLayout.EAST)
        }
        add(headerPanel, BorderLayout.NORTH)

        // Summary
        summaryLabel.border = JBUI.Borders.empty(4, 0, 8, 0)

        // Tree
        tree.isRootVisible = false
        tree.showsRootHandles = true
        tree.cellRenderer = InspectorTreeCellRenderer()

        val centerPanel = JPanel(BorderLayout()).apply {
            add(summaryLabel, BorderLayout.NORTH)
            add(JBScrollPane(tree), BorderLayout.CENTER)
        }
        add(centerPanel, BorderLayout.CENTER)

        // Refresh action
        refreshButton.addActionListener { refreshSmells() }
    }

    private fun refreshSmells() {
        rootNode.removeAllChildren()

        val editor = FileEditorManager.getInstance(project).selectedEditor
        val virtualFile = editor?.file ?: run {
            summaryLabel.text = "No file is currently open."
            treeModel.reload()
            return
        }

        ReadAction.run<RuntimeException> {
            val psiFile = PsiManager.getInstance(project).findFile(virtualFile)
            if (psiFile !is KtFile) {
                summaryLabel.text = "Current file is not a Kotlin file."
                treeModel.reload()
                return@run
            }

            var totalIssues = 0

            // ── Modifier Issues ──
            val modifierNode = DefaultMutableTreeNode("🔧 Modifier Issues")
            val modifierChains = PsiTreeUtil.findChildrenOfType(psiFile, KtDotQualifiedExpression::class.java)
                .filter { it.parent !is KtDotQualifiedExpression }
                .filter { ComposeDetector.isModifierChain(it) }

            for (chain in modifierChains) {
                val calls = ComposeDetector.getModifierCalls(chain)
                if (calls.size < 2) continue

                val smells = ModifierChainAnalyzer.analyze(calls)
                for (smell in smells) {
                    val line = psiFile.viewProvider.document
                        ?.getLineNumber(smell.element.textOffset)?.plus(1) ?: 0
                    modifierNode.add(DefaultMutableTreeNode(
                        "Line $line: ${smell.message}"
                    ))
                    totalIssues++
                }
            }
            rootNode.add(modifierNode)

            // ── Complexity Issues ──
            val complexityNode = DefaultMutableTreeNode("📊 Complexity Issues")
            val composables = ComposeDetector.findComposableFunctions(psiFile)
            for (fn in composables) {
                val metrics = ComposableAnalyzer.analyze(fn)
                if (metrics.complexityLevel != ComposableAnalyzer.ComplexityLevel.GREEN) {
                    val name = fn.name ?: "anonymous"
                    complexityNode.add(DefaultMutableTreeNode(
                        "${metrics.complexityLevel.emoji} $name — " +
                                "Score: ${metrics.complexityScore}, " +
                                "Lines: ${metrics.lineCount}, " +
                                "Params: ${metrics.parameterCount}"
                    ))
                    totalIssues++
                }

                if (fn.valueParameters.size > 8) {
                    complexityNode.add(DefaultMutableTreeNode(
                        "⚠️ ${fn.name ?: "anonymous"} has ${fn.valueParameters.size} parameters"
                    ))
                    totalIssues++
                }
            }
            rootNode.add(complexityNode)

            // ── Summary ──
            summaryLabel.text = if (totalIssues == 0) {
                "✅ No issues found in ${virtualFile.name}"
            } else {
                "⚠️ $totalIssues issue(s) found in ${virtualFile.name}"
            }

            treeModel.reload()
            // Expand all nodes
            for (i in 0 until tree.rowCount) {
                tree.expandRow(i)
            }
        }
    }

    /**
     * Custom tree cell renderer with icons and colors.
     */
    private class InspectorTreeCellRenderer : DefaultTreeCellRenderer() {
        override fun getTreeCellRendererComponent(
            tree: JTree, value: Any?, sel: Boolean, expanded: Boolean,
            leaf: Boolean, row: Int, hasFocus: Boolean
        ): Component {
            val component = super.getTreeCellRendererComponent(tree, value, sel, expanded, leaf, row, hasFocus)
            val nodeText = value.toString()

            if (component is JLabel) {
                when {
                    nodeText.contains("🔴") || nodeText.contains("ERROR") -> {
                        component.foreground = if (sel) component.foreground else JBColor.RED
                    }
                    nodeText.contains("🟡") || nodeText.contains("WARNING") -> {
                        component.foreground = if (sel) component.foreground else JBColor.ORANGE
                    }
                    nodeText.contains("🟢") || nodeText.contains("✅") -> {
                        component.foreground = if (sel) component.foreground else JBColor.GREEN.darker()
                    }
                }
                icon = null // Remove default tree icons
            }
            return component
        }
    }
}
