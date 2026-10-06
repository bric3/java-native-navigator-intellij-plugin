/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package io.github.bric3.javanativenavigator

import com.intellij.codeInsight.navigation.GotoImplementationHandler
import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.openapi.application.EDT
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.psi.PsiFile
import com.intellij.testFramework.PlatformTestUtil
import com.intellij.testFramework.common.timeoutRunBlocking
import com.intellij.testFramework.fixtures.LightJavaCodeInsightFixtureTestCase5
import kotlinx.coroutines.Dispatchers
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class KotlinJniNavigationTest : LightJavaCodeInsightFixtureTestCase5() {
    override fun getTestDataPath(): String = ""

    @Test
    fun `external member navigates to native target`() = timeoutRunBlocking(context = Dispatchers.EDT) {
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

        fixture.configureFromExistingVirtualFile(kotlinFile.virtualFile)
        fixture.editor.caretModel.moveToOffset(nameOffset)
        val data = GotoImplementationHandler()
            .getSourceAndTargetElements(fixture.editor, fixture.file)

        assertNotNull(data)
        assertEquals(nativeFile, data!!.targets.single().containingFile)
        assertTrue(
            fixture.findAllGutters().any { it.tooltipText?.contains("Has JNI candidate in") == true },
        )
        assertNativeNavigatesToKotlin(nativeFile, kotlinFile)
    }

    @Test
    fun `top level external function with JVM name navigates to native target`() =
        timeoutRunBlocking(context = Dispatchers.EDT) {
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

            fixture.configureFromExistingVirtualFile(kotlinFile.virtualFile)
            fixture.editor.caretModel.moveToOffset(kotlinFile.text.indexOf("read0"))
            val data = GotoImplementationHandler()
                .getSourceAndTargetElements(fixture.editor, fixture.file)

            assertNotNull(data)
            assertEquals(nativeFile, data!!.targets.single().containingFile)
            assertNativeNavigatesToKotlin(nativeFile, kotlinFile)
        }

    @Test
    fun `gutter requires external declaration and native candidate`() =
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

            fixture.configureFromExistingVirtualFile(kotlinFile.virtualFile)

            assertTrue(fixture.findAllGutters().none { it.tooltipText?.contains("JNI candidate") == true })
        }

    private fun assertNativeNavigatesToKotlin(nativeFile: PsiFile, kotlinFile: PsiFile) {
        fixture.configureFromExistingVirtualFile(nativeFile.virtualFile)
        fixture.editor.caretModel.moveToOffset(fixture.editor.document.text.indexOf("Java_"))
        val action = ActionManager.getInstance().getAction("JavaNativeNavigator.NavigateFromJni")

        assertNotNull(action)
        ActionManager.getInstance().tryToExecute(
            action,
            null,
            fixture.editor.contentComponent,
            javaClass.name,
            true,
        )
        PlatformTestUtil.waitWithEventsDispatching(
            "Go to Super did not open the Kotlin external declaration",
            {
                FileEditorManager.getInstance(fixture.project).selectedFiles.firstOrNull() == kotlinFile.virtualFile
            },
            5,
        )
        assertEquals(
            kotlinFile.virtualFile,
            FileEditorManager.getInstance(fixture.project).selectedFiles.firstOrNull(),
        )
    }
}
