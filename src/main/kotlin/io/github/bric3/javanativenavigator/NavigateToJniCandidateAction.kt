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
import com.intellij.psi.PsiFile
import com.intellij.psi.PsiMethod
import com.intellij.psi.PsiModifier

class NavigateToJniCandidateAction : AnAction() {
    override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.BGT

    override fun update(event: AnActionEvent) {
        val editor = event.getData(CommonDataKeys.EDITOR)
        event.presentation.isEnabledAndVisible = event.project != null && editor != null &&
            context(editor, event.getData(CommonDataKeys.PSI_FILE)) != null
    }

    override fun actionPerformed(event: AnActionEvent) {
        val editor = event.getData(CommonDataKeys.EDITOR) ?: return
        val context = context(editor, event.getData(CommonDataKeys.PSI_FILE)) ?: return
        if (context.method != null) {
            JniNavigationController.navigate(context.method, editor)
        } else {
            JniNavigationController.navigate(event.project ?: return, context.identifier!!, editor)
        }
    }

    private fun context(editor: Editor, file: PsiFile?): Context? {
        file ?: return null
        val offset = minOf(editor.caretModel.offset, maxOf(0, file.textLength - 1))
        val element = file.findElementAt(offset)
        val method = element?.let(JniMethod::fromIdentifier)
        if (method != null && method.hasModifierProperty(PsiModifier.NATIVE)) {
            return Context(method, null)
        }

        val identifier = identifierAt(editor.document.immutableCharSequence, offset)
        return if (identifier != null && JniNames.isExportName(identifier)) {
            Context(null, identifier)
        } else {
            null
        }
    }

    private fun identifierAt(text: CharSequence, originalOffset: Int): String? {
        if (text.isEmpty()) return null
        var offset = originalOffset
        if (!isIdentifierPart(text[offset]) && offset > 0 && isIdentifierPart(text[offset - 1])) offset--
        if (!isIdentifierPart(text[offset])) return null
        var start = offset
        var end = offset + 1
        while (start > 0 && isIdentifierPart(text[start - 1])) start--
        while (end < text.length && isIdentifierPart(text[end])) end++
        return text.subSequence(start, end).toString()
    }

    private fun isIdentifierPart(character: Char): Boolean =
        character == '_' || character.isLetterOrDigit()

    private data class Context(val method: PsiMethod?, val identifier: String?)
}
