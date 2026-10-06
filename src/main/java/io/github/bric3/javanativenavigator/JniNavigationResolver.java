/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package io.github.bric3.javanativenavigator;

import com.intellij.icons.AllIcons;
import com.intellij.openapi.editor.Document;
import com.intellij.openapi.fileEditor.FileDocumentManager;
import com.intellij.openapi.progress.ProgressManager;
import com.intellij.openapi.project.IndexNotReadyException;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.project.ProjectUtil;
import com.intellij.openapi.roots.JdkOrderEntry;
import com.intellij.openapi.roots.ProjectFileIndex;
import com.intellij.openapi.roots.ProjectRootManager;
import com.intellij.openapi.vfs.VfsUtilCore;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.openapi.vfs.jrt.JrtFileSystem;
import com.intellij.psi.JavaPsiFacade;
import com.intellij.psi.PsiClass;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiMethod;
import com.intellij.psi.PsiModifier;
import com.intellij.psi.SmartPointerManager;
import com.intellij.psi.search.GlobalSearchScope;
import com.intellij.psi.search.ProjectScope;
import com.intellij.psi.search.PsiSearchHelper;
import com.intellij.psi.search.UsageSearchContext;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class JniNavigationResolver {
  private static final Set<String> NATIVE_EXTENSIONS = Set.of(
      "c", "cc", "cp", "cpp", "cxx", "c++", "h", "hh", "hp", "hpp", "hxx", "h++",
      "inc", "inl", "ipp", "tcc", "tpp", "m", "mm");

  private final Project project;

  JniNavigationResolver(Project project) {
    this.project = project;
  }

  JniLookupResult findNativeTargets(PsiMethod method) {
    try {
      Map<String, JniTarget> targets = new LinkedHashMap<>();
      GlobalSearchScope scope = ProjectScope.getContentScope(project);
      Set<VirtualFile> generatedHeaders = findGeneratedHeaders(method);
      for (String identifier : JniNames.forMethod(method)) {
        for (JniTarget target : findNativeIdentifier(identifier, scope, generatedHeaders)) {
          targets.put(target.file() + ":" + target.offset(), target);
        }
      }
      return new JniLookupResult(sorted(targets.values()), false);
    } catch (IndexNotReadyException ignored) {
      return JniLookupResult.unavailable();
    }
  }

  JniLookupResult findJavaTargets(String identifier) {
    JniNames.DecodedName decoded = JniNames.decode(identifier);
    if (decoded == null) {
      return new JniLookupResult(List.of(), false);
    }

    try {
      Map<String, JniTarget> targets = new LinkedHashMap<>();
      collectJavaTargets(identifier, decoded, ProjectScope.getContentScope(project), targets);
      collectJavaTargets(identifier, decoded, ProjectScope.getAllScope(project), targets);
      return new JniLookupResult(List.copyOf(targets.values()), false);
    } catch (IndexNotReadyException ignored) {
      return JniLookupResult.unavailable();
    }
  }

  private List<JniTarget> findNativeIdentifier(
      String identifier,
      GlobalSearchScope scope,
      Set<VirtualFile> generatedHeaders) {
    Set<VirtualFile> files = new LinkedHashSet<>(generatedHeaders);
    FileDocumentManager documents = FileDocumentManager.getInstance();
    ProjectFileIndex fileIndex = ProjectFileIndex.getInstance(project);
    for (Document document : documents.getUnsavedDocuments()) {
      VirtualFile file = documents.getFile(document);
      if (file != null && scope.contains(file) && fileIndex.isInProject(file) && isNativeFile(file)) {
        files.add(file);
      }
    }

    PsiSearchHelper.getInstance(project).processCandidateFilesForText(
        scope,
        UsageSearchContext.ANY,
        true,
        identifier,
        file -> {
          if (isNativeFile(file)) {
            files.add(file);
          }
          return true;
        });

    List<JniTarget> targets = new ArrayList<>();
    VirtualFile projectDirectory = ProjectUtil.guessProjectDir(project);
    for (VirtualFile file : files) {
      ProgressManager.checkCanceled();
      SourceSnapshot source = currentText(file);
      for (int offset : CSourceIdentifiers.find(source.text(), identifier)) {
        int line = lineNumber(source.text(), offset);
        String relativePath = projectDirectory == null
            ? null
            : VfsUtilCore.getRelativePath(file, projectDirectory);
        targets.add(new JniTarget(
            project,
            (relativePath == null ? file.getPresentableUrl() : relativePath) + ':' + line,
            null,
            file,
            offset,
            identifier,
            source.modificationStamp(),
            file.getFileType().getIcon(),
            null));
      }
    }
    return targets;
  }

  private Set<VirtualFile> findGeneratedHeaders(PsiMethod method) {
    String headerName = JniNames.headerFileName(method);
    if (headerName == null) {
      return Set.of();
    }

    Set<VirtualFile> headers = new LinkedHashSet<>();
    for (VirtualFile contentRoot : ProjectRootManager.getInstance(project).getContentRoots()) {
      VirtualFile build = contentRoot.findChild("build");
      if (build != null) {
        collectHeader(build.findFileByRelativePath("generated/sources/headers"), headerName, headers);
        for (VirtualFile configuration : build.getChildren()) {
          collectHeader(configuration.findFileByRelativePath("support/headers"), headerName, headers);
        }
      }
      collectHeader(
          contentRoot.findFileByRelativePath("target/generated-sources/headers"),
          headerName,
          headers);
    }
    return headers;
  }

  private static void collectHeader(
      VirtualFile root,
      String headerName,
      Set<? super VirtualFile> headers) {
    if (root == null || !root.isDirectory()) {
      return;
    }
    VfsUtilCore.iterateChildrenRecursively(
        root,
        file -> true,
        file -> {
          ProgressManager.checkCanceled();
          if (!file.isDirectory() && headerName.equals(file.getName())) {
            headers.add(file);
          }
          return true;
        });
  }

  private void collectJavaTargets(
      String identifier,
      JniNames.DecodedName decoded,
      GlobalSearchScope scope,
      Map<String, JniTarget> targets) {
    JavaPsiFacade facade = JavaPsiFacade.getInstance(project);
    String sourceClassName = decoded.binaryClassName().replace('$', '.');
    List<PsiClass> classes = new ArrayList<>(Arrays.asList(facade.findClasses(sourceClassName, scope)));
    if (!sourceClassName.equals(decoded.binaryClassName())) {
      classes.addAll(Arrays.asList(facade.findClasses(decoded.binaryClassName(), scope)));
    }

    SmartPointerManager pointers = SmartPointerManager.getInstance(project);
    for (PsiClass psiClass : classes) {
      for (PsiMethod method : psiClass.findMethodsByName(decoded.methodName(), false)) {
        if (!method.hasModifierProperty(PsiModifier.NATIVE)
            || !JniNames.forMethod(method).contains(identifier)) {
          continue;
        }
        String key = method.getContainingFile().getVirtualFile() + ":" + method.getTextOffset();
        String label = decoded.binaryClassName() + '.' + method.getName()
            + method.getParameterList().getText();
        targets.putIfAbsent(key, new JniTarget(
            project,
            label,
            pointers.createSmartPsiElementPointer((PsiElement) method),
            null,
            -1,
            null,
            -1,
            method.getContainingFile().getIcon(0),
            javaOrigin(method)));
      }
    }
  }

  private JniTarget.Origin javaOrigin(PsiMethod method) {
    VirtualFile file = method.getContainingFile().getVirtualFile();
    if (file == null) {
      return null;
    }

    ProjectFileIndex fileIndex = ProjectFileIndex.getInstance(project);
    if (fileIndex.isInContent(file)) {
      var module = fileIndex.getModuleForFile(file);
      String label = module == null ? project.getName() : module.getName();
      return new JniTarget.Origin(label, AllIcons.Nodes.Module);
    }
    if (JrtFileSystem.PROTOCOL.equals(file.getFileSystem().getProtocol())) {
      return new JniTarget.Origin("[JRT]", AllIcons.Nodes.Module);
    }
    for (var entry : fileIndex.getOrderEntriesForFile(file)) {
      if (entry instanceof JdkOrderEntry) {
        return new JniTarget.Origin(entry.getPresentableName(), AllIcons.Nodes.Module);
      }
    }
    if (fileIndex.isInLibrarySource(file)) {
      return new JniTarget.Origin("Library source", AllIcons.Nodes.PpLib);
    }
    if (fileIndex.isInLibraryClasses(file)) {
      return new JniTarget.Origin("Library classes", AllIcons.Nodes.PpLib);
    }
    return new JniTarget.Origin(file.getPresentableUrl(), null);
  }

  private SourceSnapshot currentText(VirtualFile file) {
    Document document = FileDocumentManager.getInstance().getCachedDocument(file);
    if (document != null) {
      return new SourceSnapshot(document.getImmutableCharSequence(), document.getModificationStamp());
    }
    try {
      return new SourceSnapshot(VfsUtilCore.loadText(file), file.getModificationStamp());
    } catch (IOException ignored) {
      return new SourceSnapshot("", file.getModificationStamp());
    }
  }

  static boolean isNativeFile(VirtualFile file) {
    String extension = file.getExtension();
    return extension != null && NATIVE_EXTENSIONS.contains(extension.toLowerCase(java.util.Locale.ROOT));
  }

  private static int lineNumber(CharSequence text, int offset) {
    int line = 1;
    for (int i = 0; i < offset; i++) {
      if (text.charAt(i) == '\n') {
        line++;
      }
    }
    return line;
  }

  private static List<JniTarget> sorted(java.util.Collection<JniTarget> targets) {
    return targets.stream()
        .sorted(Comparator.comparing(JniTarget::label))
        .toList();
  }

  private record SourceSnapshot(CharSequence text, long modificationStamp) {}
}
