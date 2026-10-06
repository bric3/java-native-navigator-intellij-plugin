/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package io.github.bric3.javanativenavigator;

import com.intellij.openapi.actionSystem.ActionUpdateThread;
import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.actionSystem.CommonDataKeys;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.TextRange;
import com.intellij.psi.PsiFile;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public final class NativeJniGotoSuperAction extends AnAction {
  @Override
  public @NotNull ActionUpdateThread getActionUpdateThread() {
    return ActionUpdateThread.BGT;
  }

  @Override
  public void update(@NotNull AnActionEvent event) {
    Editor editor = event.getData(CommonDataKeys.EDITOR);
    PsiFile file = event.getData(CommonDataKeys.PSI_FILE);
    event.getPresentation().setEnabled(
        editor != null && file != null && candidateAt(file, editor) != null);
  }

  @Override
  public void actionPerformed(@NotNull AnActionEvent event) {
    Project project = event.getProject();
    Editor editor = event.getData(CommonDataKeys.EDITOR);
    PsiFile file = event.getData(CommonDataKeys.PSI_FILE);
    if (project != null && editor != null && file != null) {
      navigate(project, editor, file);
    }
  }

  static void navigate(Project project, Editor editor, PsiFile file) {
    Candidate candidate = candidateAt(file, editor);
    if (candidate != null
        && CSourceIdentifiers.find(editor.getDocument().getImmutableCharSequence(), candidate.name())
            .contains(candidate.offset())) {
      JniNavigationController.navigate(project, candidate.name(), editor);
    }
  }

  private static @Nullable Candidate candidateAt(PsiFile file, Editor editor) {
    if (file.getVirtualFile() == null
        || !JniNavigationResolver.isNativeFile(file.getVirtualFile())) {
      return null;
    }

    CharSequence text = editor.getDocument().getImmutableCharSequence();
    TextRange identifierRange = identifierRange(text, editor.getCaretModel().getOffset());
    if (identifierRange == null) {
      return null;
    }
    String identifier = text.subSequence(
        identifierRange.getStartOffset(), identifierRange.getEndOffset()).toString();
    return JniNames.isExportName(identifier)
        ? new Candidate(identifier, identifierRange.getStartOffset())
        : null;
  }

  private static @Nullable TextRange identifierRange(CharSequence text, int offset) {
    int position = Math.min(offset, text.length() - 1);
    if (position < 0) {
      return null;
    }
    if (!isIdentifierPart(text.charAt(position))) {
      if (position == 0 || !isIdentifierPart(text.charAt(position - 1))) {
        return null;
      }
      position--;
    }

    int start = position;
    while (start > 0 && isIdentifierPart(text.charAt(start - 1))) {
      start--;
    }
    int end = position + 1;
    while (end < text.length() && isIdentifierPart(text.charAt(end))) {
      end++;
    }
    return TextRange.create(start, end);
  }

  private static boolean isIdentifierPart(char character) {
    return character == '_' || Character.isLetterOrDigit(character);
  }

  private record Candidate(String name, int offset) {}
}
