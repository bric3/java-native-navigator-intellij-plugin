/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package io.github.bric3.javanativenavigator

import com.intellij.icons.AllIcons
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.project.IndexNotReadyException
import com.intellij.openapi.project.Project
import com.intellij.openapi.project.guessProjectDir
import com.intellij.openapi.roots.JdkOrderEntry
import com.intellij.openapi.roots.ProjectFileIndex
import com.intellij.openapi.roots.ProjectRootManager
import com.intellij.openapi.vfs.VfsUtilCore
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.openapi.vfs.jrt.JrtFileSystem
import com.intellij.psi.JavaPsiFacade
import com.intellij.psi.PsiMethod
import com.intellij.psi.PsiModifier
import com.intellij.psi.SmartPointerManager
import com.intellij.psi.search.GlobalSearchScope
import com.intellij.psi.search.ProjectScope
import com.intellij.psi.search.PsiSearchHelper
import com.intellij.psi.search.UsageSearchContext
import java.io.IOException
import java.util.Locale

internal class JniNavigationResolver(private val project: Project) {
    fun findNativeTargets(method: PsiMethod): JniLookupResult = try {
        val targets = linkedMapOf<String, JniTarget>()
        val scope = ProjectScope.getContentScope(project)
        val generatedHeaders = findGeneratedHeaders(method)
        for (identifier in JniNames.forMethod(method)) {
            for (target in findNativeIdentifier(identifier, scope, generatedHeaders)) {
                targets["${target.file}:${target.offset}"] = target
            }
        }
        JniLookupResult(targets.values.sortedBy(JniTarget::label), false)
    } catch (_: IndexNotReadyException) {
        JniLookupResult.unavailable()
    }

    fun findJavaTargets(identifier: String): JniLookupResult {
        val decoded = JniNames.decode(identifier) ?: return JniLookupResult(emptyList(), false)
        return try {
            val targets = linkedMapOf<String, JniTarget>()
            collectJavaTargets(identifier, decoded, ProjectScope.getContentScope(project), targets)
            collectJavaTargets(identifier, decoded, ProjectScope.getAllScope(project), targets)
            JniLookupResult(targets.values.toList(), false)
        } catch (_: IndexNotReadyException) {
            JniLookupResult.unavailable()
        }
    }

    private fun findNativeIdentifier(
        identifier: String,
        scope: GlobalSearchScope,
        generatedHeaders: Set<VirtualFile>,
    ): List<JniTarget> {
        val files = linkedSetOf<VirtualFile>().apply { addAll(generatedHeaders) }
        val documents = FileDocumentManager.getInstance()
        val fileIndex = ProjectFileIndex.getInstance(project)
        for (document in documents.unsavedDocuments) {
            val file = documents.getFile(document)
            if (file != null && scope.contains(file) && fileIndex.isInProject(file) && isNativeFile(file)) {
                files += file
            }
        }

        PsiSearchHelper.getInstance(project).processCandidateFilesForText(
            scope,
            UsageSearchContext.ANY,
            true,
            identifier,
        ) { file ->
            if (isNativeFile(file)) files += file
            true
        }

        val targets = mutableListOf<JniTarget>()
        val projectDirectory = project.guessProjectDir()
        for (file in files) {
            ProgressManager.checkCanceled()
            val source = currentText(file)
            for (offset in CSourceIdentifiers.find(source.text, identifier)) {
                val line = lineNumber(source.text, offset)
                val relativePath = projectDirectory?.let { VfsUtilCore.getRelativePath(file, it) }
                targets += JniTarget(
                    project = project,
                    label = "${relativePath ?: file.presentableUrl}:$line",
                    pointer = null,
                    file = file,
                    offset = offset,
                    expectedIdentifier = identifier,
                    modificationStamp = source.modificationStamp,
                    icon = file.fileType.icon,
                    origin = null,
                )
            }
        }
        return targets
    }

    private fun findGeneratedHeaders(method: PsiMethod): Set<VirtualFile> {
        val headerName = JniNames.headerFileName(method) ?: return emptySet()
        val headers = linkedSetOf<VirtualFile>()
        for (contentRoot in ProjectRootManager.getInstance(project).contentRoots) {
            contentRoot.findChild("build")?.let { build ->
                collectHeader(build.findFileByRelativePath("generated/sources/headers"), headerName, headers)
                build.children.forEach { configuration ->
                    collectHeader(configuration.findFileByRelativePath("support/headers"), headerName, headers)
                }
            }
            collectHeader(
                contentRoot.findFileByRelativePath("target/generated-sources/headers"),
                headerName,
                headers,
            )
        }
        return headers
    }

    private fun collectJavaTargets(
        identifier: String,
        decoded: JniNames.DecodedName,
        scope: GlobalSearchScope,
        targets: MutableMap<String, JniTarget>,
    ) {
        val facade = JavaPsiFacade.getInstance(project)
        val sourceClassName = decoded.binaryClassName.replace('$', '.')
        val classes = facade.findClasses(sourceClassName, scope).toMutableList()
        if (sourceClassName != decoded.binaryClassName) {
            classes += facade.findClasses(decoded.binaryClassName, scope)
        }

        val pointers = SmartPointerManager.getInstance(project)
        for (psiClass in classes) {
            for (method in psiClass.findMethodsByName(decoded.methodName, false)) {
                if (!method.hasModifierProperty(PsiModifier.NATIVE) ||
                    identifier !in JniNames.forMethod(method)
                ) {
                    continue
                }
                val key = "${method.containingFile.virtualFile}:${method.textOffset}"
                val label = "${decoded.binaryClassName}.${method.name}${method.parameterList.text}"
                targets.putIfAbsent(
                    key,
                    JniTarget(
                        project = project,
                        label = label,
                        pointer = pointers.createSmartPsiElementPointer(method),
                        file = null,
                        offset = -1,
                        expectedIdentifier = null,
                        modificationStamp = -1,
                        icon = method.containingFile.getIcon(0),
                        origin = javaOrigin(method),
                    ),
                )
            }
        }
    }

    private fun javaOrigin(method: PsiMethod): JniTarget.Origin? {
        val file = method.containingFile.virtualFile ?: return null
        val fileIndex = ProjectFileIndex.getInstance(project)
        if (fileIndex.isInContent(file)) {
            val label = fileIndex.getModuleForFile(file)?.name ?: project.name
            return JniTarget.Origin(label, AllIcons.Nodes.Module)
        }
        if (file.fileSystem.protocol == JrtFileSystem.PROTOCOL) {
            return JniTarget.Origin("[JRT]", AllIcons.Nodes.Module)
        }
        for (entry in fileIndex.getOrderEntriesForFile(file)) {
            if (entry is JdkOrderEntry) {
                return JniTarget.Origin(entry.presentableName, AllIcons.Nodes.Module)
            }
        }
        if (fileIndex.isInLibrarySource(file)) {
            return JniTarget.Origin("Library source", AllIcons.Nodes.PpLib)
        }
        if (fileIndex.isInLibraryClasses(file)) {
            return JniTarget.Origin("Library classes", AllIcons.Nodes.PpLib)
        }
        return JniTarget.Origin(file.presentableUrl, null)
    }

    private fun currentText(file: VirtualFile): SourceSnapshot {
        val document = FileDocumentManager.getInstance().getCachedDocument(file)
        if (document != null) {
            return SourceSnapshot(document.immutableCharSequence, document.modificationStamp)
        }
        return try {
            SourceSnapshot(VfsUtilCore.loadText(file), file.modificationStamp)
        } catch (_: IOException) {
            SourceSnapshot("", file.modificationStamp)
        }
    }

    private data class SourceSnapshot(val text: CharSequence, val modificationStamp: Long)

    companion object {
        private val NATIVE_EXTENSIONS = setOf(
            "c", "cc", "cp", "cpp", "cxx", "c++", "h", "hh", "hp", "hpp", "hxx", "h++",
            "inc", "inl", "ipp", "tcc", "tpp", "m", "mm",
        )

        fun isNativeFile(file: VirtualFile): Boolean =
            file.extension?.lowercase(Locale.ROOT) in NATIVE_EXTENSIONS

        private fun collectHeader(root: VirtualFile?, headerName: String, headers: MutableSet<VirtualFile>) {
            if (root == null || !root.isDirectory) return
            VfsUtilCore.iterateChildrenRecursively(
                root,
                { true },
                { file ->
                    ProgressManager.checkCanceled()
                    if (!file.isDirectory && file.name == headerName) headers += file
                    true
                },
            )
        }

        private fun lineNumber(text: CharSequence, offset: Int): Int =
            1 + (0 until offset).count { text[it] == '\n' }
    }
}
