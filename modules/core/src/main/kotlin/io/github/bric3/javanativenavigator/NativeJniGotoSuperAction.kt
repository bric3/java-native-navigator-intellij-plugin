/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package io.github.bric3.javanativenavigator

import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.TextRange
import com.intellij.psi.PsiFile

class NativeJniGotoSuperAction : AnAction() {
    override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.BGT

    override fun update(event: AnActionEvent) {
        val editor = event.getData(CommonDataKeys.EDITOR)
        val file = event.getData(CommonDataKeys.PSI_FILE)
        event.presentation.isEnabled = editor != null && file != null && candidateAt(file, editor) != null
    }

    override fun actionPerformed(event: AnActionEvent) {
        val project = event.project ?: return
        val editor = event.getData(CommonDataKeys.EDITOR) ?: return
        val file = event.getData(CommonDataKeys.PSI_FILE) ?: return
        navigate(project, editor, file)
    }

    companion object {
        fun navigate(project: Project, editor: Editor, file: PsiFile) {
            val candidate = candidateAt(file, editor) ?: return
            if (candidate.offset in CSourceIdentifiers.find(
                    editor.document.immutableCharSequence,
                    candidate.name,
                )
            ) {
                JniNavigationController.navigate(project, candidate.name, editor)
            }
        }

        private fun candidateAt(file: PsiFile, editor: Editor): Candidate? {
            val virtualFile = file.virtualFile ?: return null
            if (!JniNavigationResolver.isNativeFile(virtualFile)) return null

            val text = editor.document.immutableCharSequence
            val identifierRange = identifierRange(text, editor.caretModel.offset) ?: return null
            val identifier = text.subSequence(identifierRange.startOffset, identifierRange.endOffset).toString()
            return if (JniNames.isExportName(identifier)) {
                Candidate(identifier, identifierRange.startOffset)
            } else {
                null
            }
        }

        private fun identifierRange(text: CharSequence, offset: Int): TextRange? {
            var position = minOf(offset, text.length - 1)
            if (position < 0) return null
            if (!isIdentifierPart(text[position])) {
                if (position == 0 || !isIdentifierPart(text[position - 1])) return null
                position--
            }

            var start = position
            while (start > 0 && isIdentifierPart(text[start - 1])) start--
            var end = position + 1
            while (end < text.length && isIdentifierPart(text[end])) end++
            return TextRange.create(start, end)
        }

        private fun isIdentifierPart(character: Char): Boolean =
            character == '_' || character.isLetterOrDigit()
    }

    private data class Candidate(val name: String, val offset: Int)
}
