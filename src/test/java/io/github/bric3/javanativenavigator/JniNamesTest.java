/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package io.github.bric3.javanativenavigator;

import com.intellij.testFramework.fixtures.LightJavaCodeInsightFixtureTestCase;

public final class JniNamesTest extends LightJavaCodeInsightFixtureTestCase {
  public void testDirectAndLongNamesUseOnlyParameterDescriptor() {
    var file = myFixture.configureByText("FileInputStream.java", """
        package java.io;
        class FileInputStream {
          native int readBytes(byte[] bytes, int offset, int length);
        }
        """);
    var method = ((com.intellij.psi.PsiJavaFile) file).getClasses()[0].getMethods()[0];

    assertEquals(
        java.util.List.of(
            "Java_java_io_FileInputStream_readBytes",
            "Java_java_io_FileInputStream_readBytes___3BII"),
        JniNames.forMethod(method));
    assertEquals("java_io_FileInputStream.h", JniNames.headerFileName(method));
  }

  public void testNestedClassEmptySuffixAndUnderscore() {
    var file = myFixture.configureByText("LoadLibraryTest.java", """
        class LoadLibraryTest {
          class LoadLibraryClass { native void nTest(); }
          native int posix_fadvise(int fd, long offset, long length, int advice);
        }
        """);
    var outer = ((com.intellij.psi.PsiJavaFile) file).getClasses()[0];

    assertEquals(
        "Java_LoadLibraryTest_00024LoadLibraryClass_nTest__",
        JniNames.forMethod(outer.getInnerClasses()[0].getMethods()[0]).get(1));
    assertEquals(
        "LoadLibraryTest_LoadLibraryClass.h",
        JniNames.headerFileName(outer.getInnerClasses()[0].getMethods()[0]));
    assertEquals(
        "Java_LoadLibraryTest_posix_1fadvise",
        JniNames.forMethod(outer.getMethods()[0]).get(0));
  }

  public void testUnicodeArraysAndErasedGenerics() {
    var file = myFixture.configureByText("Café.java", """
        package fixture;
        class Café<T> { native void mélange(T[] values); }
        """);
    var method = ((com.intellij.psi.PsiJavaFile) file).getClasses()[0].getMethods()[0];

    assertEquals(
        "Java_fixture_Caf_000e9_m_000e9lange___3Ljava_lang_Object_2",
        JniNames.forMethod(method).get(1));
  }

  public void testDecodeRejectsMalformedAndPreservesEscapes() {
    assertNull(JniNames.decode("readBytes"));
    assertNull(JniNames.decode("Java_missingMethodDelimiter"));
    assertNull(JniNames.decode("Java_a_broken_0xx_name"));

    var decoded = JniNames.decode("Java_sun_nio_fs_LinuxNativeDispatcher_posix_1fadvise__IJJI");
    assertNotNull(decoded);
    assertEquals("sun.nio.fs.LinuxNativeDispatcher", decoded.binaryClassName());
    assertEquals("posix_fadvise", decoded.methodName());
    assertEquals("IJJI", decoded.parameterDescriptor());
  }
}
