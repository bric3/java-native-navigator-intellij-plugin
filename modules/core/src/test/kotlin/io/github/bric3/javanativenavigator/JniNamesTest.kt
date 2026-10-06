/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package io.github.bric3.javanativenavigator

import com.intellij.openapi.application.EDT
import com.intellij.psi.PsiJavaFile
import com.intellij.testFramework.common.timeoutRunBlocking
import com.intellij.testFramework.fixtures.LightJavaCodeInsightFixtureTestCase5
import kotlinx.coroutines.Dispatchers
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class JniNamesTest : LightJavaCodeInsightFixtureTestCase5() {
    override fun getTestDataPath(): String = ""

    @Test
    fun `direct and long names use only parameter descriptor`() = timeoutRunBlocking(context = Dispatchers.EDT) {
        val file = fixture.configureByText(
            "FileInputStream.java",
            """
                package java.io;
                class FileInputStream {
                  native int readBytes(byte[] bytes, int offset, int length);
                }
            """.trimIndent(),
        ) as PsiJavaFile
        val method = file.classes[0].methods[0]

        assertEquals(
            listOf(
                "Java_java_io_FileInputStream_readBytes",
                "Java_java_io_FileInputStream_readBytes___3BII",
            ),
            JniNames.forMethod(method),
        )
        assertEquals("java_io_FileInputStream.h", JniNames.headerFileName(method))
    }

    @Test
    fun `nested class empty suffix and underscore are encoded`() = timeoutRunBlocking(context = Dispatchers.EDT) {
        val file = fixture.configureByText(
            "LoadLibraryTest.java",
            """
                class LoadLibraryTest {
                  class LoadLibraryClass { native void nTest(); }
                  native int posix_fadvise(int fd, long offset, long length, int advice);
                }
            """.trimIndent(),
        ) as PsiJavaFile
        val outer = file.classes[0]

        assertEquals(
            "Java_LoadLibraryTest_00024LoadLibraryClass_nTest__",
            JniNames.forMethod(outer.innerClasses[0].methods[0])[1],
        )
        assertEquals(
            "LoadLibraryTest_LoadLibraryClass.h",
            JniNames.headerFileName(outer.innerClasses[0].methods[0]),
        )
        assertEquals(
            "Java_LoadLibraryTest_posix_1fadvise",
            JniNames.forMethod(outer.methods[0])[0],
        )
    }

    @Test
    fun `unicode arrays and erased generics are encoded`() = timeoutRunBlocking(context = Dispatchers.EDT) {
        val file = fixture.configureByText(
            "Café.java",
            """
                package fixture;
                class Café<T> { native void mélange(T[] values); }
            """.trimIndent(),
        ) as PsiJavaFile
        val method = file.classes[0].methods[0]

        assertEquals(
            "Java_fixture_Caf_000e9_m_000e9lange___3Ljava_lang_Object_2",
            JniNames.forMethod(method)[1],
        )
    }

    @Test
    fun `decode rejects malformed names and preserves escapes`() {
        assertNull(JniNames.decode("readBytes"))
        assertNull(JniNames.decode("Java_missingMethodDelimiter"))
        assertNull(JniNames.decode("Java_a_broken_0xx_name"))

        val decoded = JniNames.decode("Java_sun_nio_fs_LinuxNativeDispatcher_posix_1fadvise__IJJI")
        assertEquals("sun.nio.fs.LinuxNativeDispatcher", decoded!!.binaryClassName)
        assertEquals("posix_fadvise", decoded.methodName)
        assertEquals("IJJI", decoded.parameterDescriptor)
    }
}
