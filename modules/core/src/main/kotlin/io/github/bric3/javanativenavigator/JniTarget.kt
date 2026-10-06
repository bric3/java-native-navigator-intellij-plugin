/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package io.github.bric3.javanativenavigator

import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.fileEditor.OpenFileDescriptor
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.TextRange
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.PsiManager
import com.intellij.psi.SmartPsiElementPointer
import com.intellij.psi.impl.FakePsiElement
import javax.swing.Icon

internal data class JniTarget(
    val project: Project,
    val label: String,
    val pointer: SmartPsiElementPointer<out PsiElement>?,
    val file: VirtualFile?,
    val offset: Int,
    val expectedIdentifier: String?,
    val modificationStamp: Long,
    val icon: Icon?,
    val origin: Origin?,
) {
    data class Origin(val label: String, val icon: Icon?)

    fun element(): PsiElement? = pointer?.element

    fun navigationElement(): PsiElement? {
        element()?.let { return it }
        val targetFile = file ?: return null
        val identifier = expectedIdentifier ?: return null
        if (!isValid()) return null
        val psiFile = PsiManager.getInstance(project).findFile(targetFile) ?: return null
        return NativeElement(this, psiFile, identifier)
    }

    fun isValid(): Boolean {
        pointer?.let { return it.element != null }
        val targetFile = file ?: return false
        val identifier = expectedIdentifier ?: return false
        if (!targetFile.isValid) return false
        val document = FileDocumentManager.getInstance().getCachedDocument(targetFile)
            ?: return targetFile.modificationStamp == modificationStamp
        if (document.modificationStamp != modificationStamp ||
            offset < 0 || offset + identifier.length > document.textLength
        ) {
            return false
        }
        return identifier.contentEquals(
            document.immutableCharSequence.subSequence(offset, offset + identifier.length),
        )
    }

    fun navigate() {
        val element = element()
        if (element != null) {
            val navigationElement = element.navigationElement
            val targetFile = navigationElement.containingFile.virtualFile
            if (targetFile != null) {
                OpenFileDescriptor(project, targetFile, navigationElement.textOffset).navigate(true)
            }
        } else if (isValid()) {
            OpenFileDescriptor(project, file!!, offset).navigate(true)
        }
    }

    private class NativeElement(
        private val target: JniTarget,
        private val containingFile: PsiFile,
        private val name: String,
    ) : FakePsiElement() {
        override fun getParent(): PsiElement = containingFile

        override fun getContainingFile(): PsiFile = containingFile

        override fun getTextRange(): TextRange = TextRange.from(target.offset, name.length)

        override fun getStartOffsetInParent(): Int = target.offset

        override fun getTextOffset(): Int = target.offset

        override fun getTextLength(): Int = name.length

        override fun getText(): String = name

        override fun getName(): String = name

        override fun getPresentableText(): String = name

        override fun getLocationString(): String = target.label

        override fun getIcon(flags: Int): Icon? = target.icon

        override fun isValid(): Boolean = target.isValid()

        override fun navigate(requestFocus: Boolean) = target.navigate()

        override fun canNavigate(): Boolean = target.isValid()

        override fun canNavigateToSource(): Boolean = canNavigate()

        override fun toString(): String = "JNI candidate ${target.label}"
    }
}
