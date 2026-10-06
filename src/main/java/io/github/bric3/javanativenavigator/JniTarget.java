/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package io.github.bric3.javanativenavigator;

import com.intellij.openapi.fileEditor.FileDocumentManager;
import com.intellij.openapi.fileEditor.OpenFileDescriptor;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.TextRange;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiFile;
import com.intellij.psi.PsiManager;
import com.intellij.psi.SmartPsiElementPointer;
import com.intellij.psi.impl.FakePsiElement;
import javax.swing.Icon;
import org.jetbrains.annotations.Nullable;

record JniTarget(
    Project project,
    String label,
    @Nullable SmartPsiElementPointer<PsiElement> pointer,
    @Nullable VirtualFile file,
    int offset,
    @Nullable String expectedIdentifier,
    long modificationStamp,
    @Nullable Icon icon,
    @Nullable Origin origin) {

  record Origin(String label, @Nullable Icon icon) {}

  @Nullable PsiElement element() {
    return pointer == null ? null : pointer.getElement();
  }

  @Nullable PsiElement navigationElement() {
    PsiElement element = element();
    if (element != null) {
      return element;
    }
    if (file == null || expectedIdentifier == null || !isValid()) {
      return null;
    }
    PsiFile psiFile = PsiManager.getInstance(project).findFile(file);
    return psiFile == null ? null : new NativeElement(this, psiFile, expectedIdentifier);
  }

  boolean isValid() {
    if (pointer != null) {
      return pointer.getElement() != null;
    }
    if (file == null || !file.isValid() || expectedIdentifier == null) {
      return false;
    }
    var document = FileDocumentManager.getInstance().getCachedDocument(file);
    if (document == null) {
      return file.getModificationStamp() == modificationStamp;
    }
    if (document.getModificationStamp() != modificationStamp
        || offset < 0 || offset + expectedIdentifier.length() > document.getTextLength()) {
      return false;
    }
    return expectedIdentifier.contentEquals(
        document.getImmutableCharSequence().subSequence(offset, offset + expectedIdentifier.length()));
  }

  void navigate() {
    PsiElement element = element();
    if (element != null) {
      PsiElement navigationElement = element.getNavigationElement();
      VirtualFile targetFile = navigationElement.getContainingFile().getVirtualFile();
      if (targetFile != null) {
        new OpenFileDescriptor(project, targetFile, navigationElement.getTextOffset()).navigate(true);
      }
    } else if (isValid()) {
      new OpenFileDescriptor(project, file, offset).navigate(true);
    }
  }

  private static final class NativeElement extends FakePsiElement {
    private final JniTarget target;
    private final PsiFile containingFile;
    private final String name;

    private NativeElement(JniTarget target, PsiFile containingFile, String name) {
      this.target = target;
      this.containingFile = containingFile;
      this.name = name;
    }

    @Override
    public PsiElement getParent() {
      return containingFile;
    }

    @Override
    public PsiFile getContainingFile() {
      return containingFile;
    }

    @Override
    public TextRange getTextRange() {
      return TextRange.from(target.offset, name.length());
    }

    @Override
    public int getStartOffsetInParent() {
      return target.offset;
    }

    @Override
    public int getTextOffset() {
      return target.offset;
    }

    @Override
    public int getTextLength() {
      return name.length();
    }

    @Override
    public String getText() {
      return name;
    }

    @Override
    public String getName() {
      return name;
    }

    @Override
    public String getPresentableText() {
      return name;
    }

    @Override
    public String getLocationString() {
      return target.label;
    }

    @Override
    public Icon getIcon(int flags) {
      return target.icon();
    }

    @Override
    public boolean isValid() {
      return target.isValid();
    }

    @Override
    public void navigate(boolean requestFocus) {
      target.navigate();
    }

    @Override
    public boolean canNavigate() {
      return target.isValid();
    }

    @Override
    public boolean canNavigateToSource() {
      return canNavigate();
    }

    @Override
    public String toString() {
      return "JNI candidate " + target.label;
    }
  }
}
