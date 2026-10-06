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
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiMethod;
import com.intellij.psi.PsiModifier;
import com.intellij.psi.util.PsiTreeUtil;
import java.util.Objects;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public final class NavigateToJniCandidateAction extends AnAction {
  @Override
  public @NotNull ActionUpdateThread getActionUpdateThread() {
    return ActionUpdateThread.BGT;
  }

  @Override
  public void update(@NotNull AnActionEvent event) {
    Editor editor = event.getData(CommonDataKeys.EDITOR);
    var project = event.getProject();
    event.getPresentation().setEnabledAndVisible(
        project != null && editor != null && context(editor, event.getData(CommonDataKeys.PSI_FILE)) != null);
  }

  @Override
  public void actionPerformed(@NotNull AnActionEvent event) {
    Editor editor = Objects.requireNonNull(event.getData(CommonDataKeys.EDITOR));
    Context context = context(editor, event.getData(CommonDataKeys.PSI_FILE));
    if (context == null) {
      return;
    }
    if (context.method() != null) {
      JniNavigationController.navigate(context.method(), editor);
    } else {
      JniNavigationController.navigate(Objects.requireNonNull(event.getProject()), context.identifier(), editor);
    }
  }

  private static @Nullable Context context(Editor editor, @Nullable com.intellij.psi.PsiFile file) {
    if (file == null) {
      return null;
    }
    int offset = Math.min(editor.getCaretModel().getOffset(), Math.max(0, file.getTextLength() - 1));
    PsiElement element = file.findElementAt(offset);
    PsiMethod method = PsiTreeUtil.getParentOfType(element, PsiMethod.class, false);
    if (method != null && method.hasModifierProperty(PsiModifier.NATIVE)) {
      return new Context(method, null);
    }

    String identifier = identifierAt(editor.getDocument().getImmutableCharSequence(), offset);
    return identifier != null && JniNames.isExportName(identifier)
        ? new Context(null, identifier)
        : null;
  }

  private static @Nullable String identifierAt(CharSequence text, int offset) {
    if (text.isEmpty()) {
      return null;
    }
    if (!isIdentifierPart(text.charAt(offset)) && offset > 0 && isIdentifierPart(text.charAt(offset - 1))) {
      offset--;
    }
    if (!isIdentifierPart(text.charAt(offset))) {
      return null;
    }
    int start = offset;
    int end = offset + 1;
    while (start > 0 && isIdentifierPart(text.charAt(start - 1))) {
      start--;
    }
    while (end < text.length() && isIdentifierPart(text.charAt(end))) {
      end++;
    }
    return text.subSequence(start, end).toString();
  }

  private static boolean isIdentifierPart(char character) {
    return character == '_' || Character.isLetterOrDigit(character);
  }

  private record Context(@Nullable PsiMethod method, @Nullable String identifier) {}
}
