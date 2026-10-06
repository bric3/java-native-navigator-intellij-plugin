/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package io.github.bric3.javanativenavigator

import com.intellij.codeInsight.daemon.LineMarkerInfo
import com.intellij.codeInsight.navigation.GotoImplementationHandler
import com.intellij.ide.plugins.DynamicPlugins
import com.intellij.ide.plugins.PluginMainDescriptor
import com.intellij.ide.plugins.PluginManagerCore
import com.intellij.openapi.application.EDT
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.extensions.PluginId
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.keymap.KeymapUtil
import com.intellij.openapi.roots.ProjectRootManager
import com.intellij.psi.JavaPsiFacade
import com.intellij.psi.PsiDocumentManager
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiJavaFile
import com.intellij.psi.PsiMethod
import com.intellij.psi.PsiModifier
import com.intellij.psi.search.GlobalSearchScope
import com.intellij.psi.search.searches.DefinitionsScopedSearch
import com.intellij.testFramework.PlatformTestUtil
import com.intellij.testFramework.PsiTestUtil
import com.intellij.testFramework.common.timeoutRunBlocking
import com.intellij.testFramework.fixtures.LightJavaCodeInsightFixtureTestCase5
import com.intellij.ui.SimpleColoredComponent
import com.intellij.util.ui.UIUtil
import java.awt.Insets
import java.awt.event.MouseEvent
import javax.swing.JList
import javax.swing.JPanel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class JniNavigationResolverTest : LightJavaCodeInsightFixtureTestCase5() {
    private val project get() = fixture.project
    private val module get() = fixture.module

    override fun getTestDataPath(): String = ""

    @Test
    fun `plugin can be unloaded without restart`() = timeoutRunBlocking(context = Dispatchers.EDT) {
        val descriptor = PluginManagerCore.getPlugin(
            PluginId.getId("io.github.bric3.java-native-navigator"),
        )

        assertTrue(descriptor is PluginMainDescriptor)
        val reason = DynamicPlugins.validateCanUnloadWithoutRestart(descriptor as PluginMainDescriptor)
        assertNull(reason, reason)
    }

    @Test
    fun `resolves both directions and preserves ambiguity`() = timeoutRunBlocking(context = Dispatchers.EDT) {
        val javaFile = fixture.addFileToProject(
            "fixture/Native.java",
            """
                package fixture;
                class Native { native int read(byte[] bytes); }
            """.trimIndent(),
        ) as PsiJavaFile
        fixture.addFileToProject(
            "unix/Native.c",
            "int Java_fixture_Native_read(JNIEnv *env, jobject self, jbyteArray bytes) { return 0; }",
        )
        fixture.addFileToProject(
            "windows/Native.c",
            "int Java_fixture_Native_read(JNIEnv *env, jobject self, jbyteArray bytes) { return 1; }",
        )
        val method = javaFile.classes[0].methods[0]
        val resolver = JniNavigationResolver(project)

        val nativeTargets = resolver.findNativeTargets(method).targets
        assertEquals(2, nativeTargets.size)
        assertEquals(
            listOf("unix/Native.c:1", "windows/Native.c:1"),
            nativeTargets.map(JniTarget::label),
        )
        assertNotNull(withContext(Dispatchers.Default) { nativeTargets.first().icon })
        assertEquals(1, resolver.findJavaTargets("Java_fixture_Native_read").targets.size)
        assertTrue(resolver.findJavaTargets("Java_fixture_Native_other").targets.isEmpty())
    }

    @Test
    fun `resolves Kotlin external member in both directions`() = timeoutRunBlocking(context = Dispatchers.EDT) {
        fixture.addFileToProject(
            "fixture/Native.kt",
            """
                package fixture
                class Native { external fun read(bytes: ByteArray): Int }
            """.trimIndent(),
        )
        val nativeFile = fixture.addFileToProject(
            "native/Native.c",
            "int Java_fixture_Native_read(JNIEnv *env, jobject self, jbyteArray bytes) { return 0; }",
        )
        val method = JavaPsiFacade.getInstance(project)
            .findClass("fixture.Native", GlobalSearchScope.projectScope(project))!!
            .findMethodsByName("read", false)
            .single()
        val resolver = JniNavigationResolver(project)

        assertTrue(method.hasModifierProperty(PsiModifier.NATIVE))
        assertEquals(nativeFile.virtualFile, resolver.findNativeTargets(method).targets.single().file)
        assertEquals(method, resolver.findJavaTargets("Java_fixture_Native_read").targets.single().element())
    }

    @Test
    fun `Kotlin gutter and implementation action navigate to native target`() =
        timeoutRunBlocking(context = Dispatchers.EDT) {
            val kotlinFile = fixture.addFileToProject(
                "fixture/Native.kt",
                """
                    package fixture
                    class Native { external fun read0(): Int }
                """.trimIndent(),
            )
            val nativeFile = fixture.addFileToProject(
                "native/Native.c",
                "int Java_fixture_Native_read0(JNIEnv *env, jobject self) { return 0; }",
            )
            val nameOffset = kotlinFile.text.indexOf("read0")
            val identifier = kotlinFile.findElementAt(nameOffset)!!
            val marker = lineMarker(identifier)

            assertNotNull(marker)
            assertTrue(marker!!.lineMarkerTooltip!!.contains("Has JNI candidate in"))

            fixture.configureFromExistingVirtualFile(kotlinFile.virtualFile)
            fixture.editor.caretModel.moveToOffset(nameOffset)
            val data = GotoImplementationHandler()
                .getSourceAndTargetElements(fixture.editor, fixture.file)

            assertNotNull(data)
            assertEquals(nativeFile, data!!.targets.single().containingFile)
        }

    @Test
    fun `Kotlin gutter requires external declaration and native candidate`() =
        timeoutRunBlocking(context = Dispatchers.EDT) {
            val kotlinFile = fixture.addFileToProject(
                "fixture/Native.kt",
                """
                    package fixture
                    class Native {
                        external fun missing(): Int
                        fun read0(): Int = 0
                    }
                """.trimIndent(),
            )
            fixture.addFileToProject(
                "native/Native.c",
                "int Java_fixture_Native_read0(JNIEnv *env, jobject self) { return 0; }",
            )

            assertNull(lineMarker(kotlinFile.findElementAt(kotlinFile.text.indexOf("missing"))!!))
            assertNull(lineMarker(kotlinFile.findElementAt(kotlinFile.text.indexOf("read0"))!!))
        }

    @Test
    fun `native go to super navigates to Kotlin external member`() = timeoutRunBlocking(context = Dispatchers.EDT) {
        val kotlinFile = fixture.addFileToProject(
            "fixture/Native.kt",
            """
                package fixture
                class Native { external fun read0(): Int }
            """.trimIndent(),
        )
        val nativeFile = fixture.addFileToProject(
            "native/Native.c",
            "int Java_fixture_Native_read0(JNIEnv *env, jobject self) { return 0; }",
        )

        assertGotoSuperNavigatesToDeclaration(
            nativeFile,
            kotlinFile.findElementAt(kotlinFile.text.indexOf("read0"))!!,
        )
    }

    @Test
    fun `resolves Kotlin top level external function with JVM name`() = timeoutRunBlocking(context = Dispatchers.EDT) {
        val kotlinFile = fixture.addFileToProject(
            "fixture/Native.kt",
            """
                @file:JvmName("NativeBindings")
                package fixture
                external fun read0(): Int
            """.trimIndent(),
        )
        val nativeFile = fixture.addFileToProject(
            "native/Native.c",
            "int Java_fixture_NativeBindings_read0(JNIEnv *env, jclass owner) { return 0; }",
        )
        val method = JniMethod.fromIdentifier(
            kotlinFile.findElementAt(kotlinFile.text.indexOf("read0"))!!,
        )!!
        val resolver = JniNavigationResolver(project)

        assertEquals("Java_fixture_NativeBindings_read0", JniNames.forMethod(method).first())
        assertEquals(nativeFile.virtualFile, resolver.findNativeTargets(method).targets.single().file)
        assertEquals(
            method,
            resolver.findJavaTargets("Java_fixture_NativeBindings_read0").targets.single().element(),
        )
    }

    @Test
    fun `includes generated header outside indexed project content`() = timeoutRunBlocking(context = Dispatchers.EDT) {
        val javaFile = fixture.addFileToProject(
            "fixture/Native.java",
            """
                package fixture;
                class Native { native int read0(); }
            """.trimIndent(),
        ) as PsiJavaFile
        fixture.addFileToProject(
            "native/Native.c",
            "int Java_fixture_Native_read0(JNIEnv *env, jobject self) { return 0; }",
        )
        val header = fixture.addFileToProject(
            "build/idea/support/headers/fixture/fixture_Native.h",
            "JNIEXPORT jint JNICALL Java_fixture_Native_read0(JNIEnv *, jobject);",
        )
        val contentRoot = ProjectRootManager.getInstance(project).contentRoots[0]
        PsiTestUtil.addExcludedRoot(module, contentRoot.findChild("build")!!)

        val targets = JniNavigationResolver(project)
            .findNativeTargets(javaFile.classes[0].methods[0])
            .targets

        assertEquals(2, targets.size, targets.toString())
        assertTrue(targets.any { it.file == header.virtualFile })
        assertTrue(targets.all { it.icon != null })
    }

    @Test
    fun `long name selects one overload`() = timeoutRunBlocking(context = Dispatchers.EDT) {
        val file = fixture.addFileToProject(
            "fixture/Overloaded.java",
            """
                package fixture;
                class Overloaded {
                  native void run(boolean enabled);
                  native void run(boolean enabled, java.lang.String label);
                }
            """.trimIndent(),
        ) as PsiJavaFile
        assertEquals(
            "Java_fixture_Overloaded_run__ZLjava_lang_String_2",
            JniNames.forMethod(file.classes[0].methods[1])[1],
        )

        val result = JniNavigationResolver(project)
            .findJavaTargets("Java_fixture_Overloaded_run__ZLjava_lang_String_2")

        assertEquals(1, result.targets.size)
        val target = result.targets.first().element() as PsiMethod?
        assertNotNull(target)
        assertEquals(2, target!!.parameterList.parametersCount)
    }

    @Test
    fun `go to implementation finds private native method target`() = timeoutRunBlocking(context = Dispatchers.EDT) {
        val javaFile = fixture.addFileToProject(
            "fixture/Native.java",
            """
                package fixture;
                class Native { private native int readBytes(byte[] bytes, int offset, int length); }
            """.trimIndent(),
        ) as PsiJavaFile
        val nativeFile = fixture.addFileToProject(
            "native/Native.c",
            "int Java_fixture_Native_readBytes(JNIEnv *env, jobject self, jbyteArray bytes) { return 0; }",
        )
        val method = javaFile.classes[0].methods[0]
        val methodOffset = method.nameIdentifier!!.textOffset
        fixture.configureFromExistingVirtualFile(javaFile.virtualFile)
        fixture.editor.caretModel.moveToOffset(methodOffset)

        val data = GotoImplementationHandler()
            .getSourceAndTargetElements(fixture.editor, fixture.file)

        assertNotNull(data)
        assertEquals(1, data!!.targets.size)
        assertEquals(nativeFile, data.targets[0].containingFile)
    }

    @Test
    fun `definition search finds native target outside Java search scope`() = timeoutRunBlocking(context = Dispatchers.EDT) {
        val javaFile = fixture.addFileToProject(
            "fixture/Native.java",
            """
                package fixture;
                class Native { private native int read0(); }
            """.trimIndent(),
        ) as PsiJavaFile
        val nativeFile = fixture.addFileToProject(
            "native/Native.c",
            "int Java_fixture_Native_read0(JNIEnv *env, jobject self) { return 0; }",
        )
        val method = javaFile.classes[0].methods[0]
        val parameters = DefinitionsScopedSearch.SearchParameters(
            method,
            GlobalSearchScope.fileScope(project, javaFile.virtualFile),
            true,
        )
        val targets = mutableListOf<PsiElement>()

        assertTrue(JniDefinitionsSearcher().execute(parameters, targets::add))
        assertEquals(1, targets.size)
        assertEquals(nativeFile, targets.first().containingFile)
    }

    @Test
    fun `Java candidate renders project module origin`() = timeoutRunBlocking(context = Dispatchers.EDT) {
        fixture.addFileToProject(
            "fixture/Native.java",
            """
                package fixture;
                class Native { private native int read0(); }
            """.trimIndent(),
        )

        val targets = JniNavigationResolver(project)
            .findJavaTargets("Java_fixture_Native_read0")
            .targets

        assertEquals(1, targets.size)
        val target = targets.first()
        assertNotNull(target.icon)
        assertNotNull(target.origin)
        assertEquals(module.name, target.origin!!.label)
        assertNotNull(target.origin.icon)

        val rendered = JniNavigationController.targetRenderer()
            .getListCellRendererComponent(JList(), target, 0, false, false)
        assertTrue(rendered is JPanel)
        val panel = rendered as JPanel
        assertEquals(UIUtil.getListCellPadding(), panel.border.getBorderInsets(panel))
        val components = panel.components.filterIsInstance<SimpleColoredComponent>()
        assertTrue(components.any { component ->
            target.origin.icon == component.icon &&
                target.origin.label.contentEquals(component.getCharSequence(false))
        })
        assertTrue(components.all { it.ipad == Insets(0, 0, 0, 0) })
    }

    @Test
    fun `Java gutter uses implementation style tooltip`() = timeoutRunBlocking(context = Dispatchers.EDT) {
        val javaFile = fixture.addFileToProject(
            "fixture/Native.java",
            """
                package fixture;
                class Native { private native int readBytes(byte[] bytes, int offset, int length); }
            """.trimIndent(),
        ) as PsiJavaFile
        fixture.addFileToProject(
            "native/Native.c",
            "int Java_fixture_Native_readBytes(JNIEnv *env, jobject self, jbyteArray bytes) { return 0; }",
        )
        val marker = javaMarker(javaFile.classes[0].methods[0])

        assertNotNull(marker)
        val tooltip = marker!!.lineMarkerTooltip
        assertNotNull(tooltip)
        assertTrue(tooltip!!.contains("Has JNI candidate in"), tooltip)
        assertTrue(tooltip.contains("Native.c"), tooltip)
        assertTrue(tooltip.contains("navigate"), tooltip)
    }

    @Test
    fun `Java gutter is absent without native candidate`() = timeoutRunBlocking(context = Dispatchers.EDT) {
        val javaFile = fixture.addFileToProject(
            "fixture/Native.java",
            """
                package fixture;
                class Native { private native int fake(); }
            """.trimIndent(),
        ) as PsiJavaFile

        assertNull(javaMarker(javaFile.classes[0].methods[0]))
    }

    @Test
    fun `native gutter uses implementation style tooltip`() = timeoutRunBlocking(context = Dispatchers.EDT) {
        fixture.addFileToProject(
            "fixture/Native.java",
            """
                package fixture;
                class Native { private native int read0(); }
            """.trimIndent(),
        )

        val tooltip = NativeJniLineMarkerProvider.tooltip(project, "Java_fixture_Native_read0")

        assertTrue(tooltip.contains("Has JVM native declaration in"), tooltip)
        assertTrue(tooltip.contains("Native"), tooltip)
        assertTrue(tooltip.contains(KeymapUtil.getFirstKeyboardShortcutText("GotoSuperMethod")), tooltip)
        assertEquals(
            KeymapUtil.getFirstKeyboardShortcutText("GotoSuperMethod"),
            KeymapUtil.getFirstKeyboardShortcutText("JavaNativeNavigator.NavigateFromJni"),
        )
    }

    @Test
    fun `native go to super navigates to Java method`() = timeoutRunBlocking(context = Dispatchers.EDT) {
        val javaFile = fixture.addFileToProject(
            "fixture/Native.java",
            """
                package fixture;
                class Native { private native int read0(); }
            """.trimIndent(),
        ) as PsiJavaFile
        val nativeFile = fixture.addFileToProject(
            "native/Native.c",
            "int Java_fixture_Native_read0(JNIEnv *env, jobject self) { return 0; }",
        )
        val headerFile = fixture.addFileToProject(
            "native/fixture_Native.h",
            "JNIEXPORT jint JNICALL Java_fixture_Native_read0(JNIEnv *, jobject);",
        )

        assertGotoSuperNavigatesToDeclaration(nativeFile, javaFile)
        assertGotoSuperNavigatesToDeclaration(headerFile, javaFile)
    }

    @Test
    fun `Java gutter click navigates to native target`() = timeoutRunBlocking(context = Dispatchers.EDT) {
        val javaFile = fixture.addFileToProject(
            "fixture/Native.java",
            """
                package fixture;
                class Native { private native int read0(); }
            """.trimIndent(),
        ) as PsiJavaFile
        val nativeFile = fixture.addFileToProject(
            "native/Native.c",
            "int Java_fixture_Native_read0(JNIEnv *env, jobject self) { return 0; }",
        )
        val marker = javaMarker(javaFile.classes[0].methods[0])
        fixture.configureFromExistingVirtualFile(javaFile.virtualFile)

        assertNotNull(marker)
        assertNotNull(marker!!.navigationHandler)
        val component = fixture.editor.contentComponent
        marker.navigationHandler!!.navigate(
            MouseEvent(component, MouseEvent.MOUSE_CLICKED, 0, 0, 0, 0, 1, false),
            marker.element,
        )
        PlatformTestUtil.waitWithEventsDispatching(
            "JNI gutter navigation did not open the native target",
            {
                FileEditorManager.getInstance(project).selectedFiles.firstOrNull() == nativeFile.virtualFile
            },
            5,
        )
        assertEquals(nativeFile.virtualFile, FileEditorManager.getInstance(project).selectedFiles[0])
    }

    @Test
    fun `unsaved native addition is found and stale offset is rejected`() = timeoutRunBlocking(context = Dispatchers.EDT) {
        val javaFile = fixture.addFileToProject(
            "fixture/Native.java",
            """
                package fixture;
                class Native { native void added(); }
            """.trimIndent(),
        ) as PsiJavaFile
        val nativeFile = fixture.addFileToProject("native/Native.c", "/* initially empty */\n")
        val document = PsiDocumentManager.getInstance(project).getDocument(nativeFile)
        assertNotNull(document)
        WriteCommandAction.runWriteCommandAction(project) {
            document!!.insertString(
                document.textLength,
                "void Java_fixture_Native_added(void) {}\n",
            )
        }

        val result = JniNavigationResolver(project).findNativeTargets(javaFile.classes[0].methods[0])

        assertEquals(1, result.targets.size)
        val target = result.targets.first()
        assertTrue(target.isValid())
        WriteCommandAction.runWriteCommandAction(project) { document!!.insertString(0, "\n") }
        assertFalse(target.isValid())
    }

    private fun javaMarker(method: PsiMethod): LineMarkerInfo<PsiElement>? =
        lineMarker(method.nameIdentifier!!)

    @Suppress("UNCHECKED_CAST")
    private fun lineMarker(identifier: PsiElement): LineMarkerInfo<PsiElement>? {
        val markers = mutableListOf<LineMarkerInfo<*>>()
        JvmJniLineMarkerProvider().collectSlowLineMarkers(
            listOf(identifier),
            markers,
        )
        assertTrue(markers.size <= 1)
        return markers.firstOrNull() as LineMarkerInfo<PsiElement>?
    }

    private fun assertGotoSuperNavigatesToDeclaration(source: PsiElement, declaration: PsiElement) {
        fixture.configureFromExistingVirtualFile(source.containingFile.virtualFile)
        val offset = fixture.editor.document.text.indexOf("Java_fixture_Native_read0")
        fixture.editor.caretModel.moveToOffset(offset)
        NativeJniGotoSuperAction.navigate(project, fixture.editor, fixture.file)

        PlatformTestUtil.waitWithEventsDispatching(
            "Go to Super did not open the Java native declaration",
            {
                FileEditorManager.getInstance(project).selectedFiles.firstOrNull() ==
                    declaration.containingFile.virtualFile
            },
            5,
        )
        assertEquals(
            declaration.containingFile.virtualFile,
            FileEditorManager.getInstance(project).selectedFiles[0],
        )
    }
}
