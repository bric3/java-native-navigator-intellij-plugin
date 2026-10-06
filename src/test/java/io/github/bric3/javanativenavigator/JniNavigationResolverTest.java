/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package io.github.bric3.javanativenavigator;

import com.intellij.codeInsight.daemon.LineMarkerInfo;
import com.intellij.codeInsight.navigation.GotoImplementationHandler;
import com.intellij.ide.plugins.DynamicPlugins;
import com.intellij.ide.plugins.PluginMainDescriptor;
import com.intellij.ide.plugins.PluginManagerCore;
import com.intellij.openapi.command.WriteCommandAction;
import com.intellij.openapi.extensions.PluginId;
import com.intellij.openapi.fileEditor.FileEditorManager;
import com.intellij.openapi.keymap.KeymapUtil;
import com.intellij.openapi.roots.ProjectRootManager;
import com.intellij.psi.PsiDocumentManager;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiJavaFile;
import com.intellij.psi.PsiMethod;
import com.intellij.psi.search.GlobalSearchScope;
import com.intellij.psi.search.searches.DefinitionsScopedSearch;
import com.intellij.testFramework.PlatformTestUtil;
import com.intellij.testFramework.PsiTestUtil;
import com.intellij.testFramework.fixtures.LightJavaCodeInsightFixtureTestCase;
import com.intellij.ui.SimpleColoredComponent;
import com.intellij.util.concurrency.AppExecutorUtil;
import com.intellij.util.ui.UIUtil;
import java.awt.Insets;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JList;
import javax.swing.JPanel;

public final class JniNavigationResolverTest extends LightJavaCodeInsightFixtureTestCase {
  public void testPluginCanBeUnloadedWithoutRestart() {
    var descriptor = PluginManagerCore.getPlugin(
        PluginId.getId("io.github.bric3.java-native-navigator"));

    assertInstanceOf(descriptor, PluginMainDescriptor.class);
    String reason = DynamicPlugins.INSTANCE.validateCanUnloadWithoutRestart(
        (PluginMainDescriptor) descriptor);
    assertNull(reason, reason);
  }

  public void testResolvesBothDirectionsAndPreservesAmbiguity() throws Exception {
    var javaFile = (PsiJavaFile) myFixture.addFileToProject("fixture/Native.java", """
        package fixture;
        class Native { native int read(byte[] bytes); }
        """);
    myFixture.addFileToProject("unix/Native.c", """
        int Java_fixture_Native_read(JNIEnv *env, jobject self, jbyteArray bytes) { return 0; }
        """);
    myFixture.addFileToProject("windows/Native.c", """
        int Java_fixture_Native_read(JNIEnv *env, jobject self, jbyteArray bytes) { return 1; }
        """);
    var method = javaFile.getClasses()[0].getMethods()[0];
    var resolver = new JniNavigationResolver(getProject());

    var nativeTargets = resolver.findNativeTargets(method).targets();
    assertEquals(2, nativeTargets.size());
    assertEquals(
        List.of("unix/Native.c:1", "windows/Native.c:1"),
        nativeTargets.stream().map(JniTarget::label).toList());
    assertNotNull(AppExecutorUtil.getAppExecutorService()
        .submit(nativeTargets.getFirst()::icon)
        .get());
    assertEquals(1, resolver.findJavaTargets("Java_fixture_Native_read").targets().size());
    assertTrue(resolver.findJavaTargets("Java_fixture_Native_other").targets().isEmpty());
  }

  public void testIncludesGeneratedHeaderOutsideIndexedProjectContent() {
    var javaFile = (PsiJavaFile) myFixture.addFileToProject("fixture/Native.java", """
        package fixture;
        class Native { native int read0(); }
        """);
    myFixture.addFileToProject("native/Native.c", """
        int Java_fixture_Native_read0(JNIEnv *env, jobject self) { return 0; }
        """);
    var header = myFixture.addFileToProject(
        "build/idea/support/headers/fixture/fixture_Native.h", """
        JNIEXPORT jint JNICALL Java_fixture_Native_read0(JNIEnv *, jobject);
        """);
    var contentRoot = ProjectRootManager.getInstance(getProject()).getContentRoots()[0];
    PsiTestUtil.addExcludedRoot(getModule(), contentRoot.findChild("build"));

    var targets = new JniNavigationResolver(getProject())
        .findNativeTargets(javaFile.getClasses()[0].getMethods()[0])
        .targets();

    assertEquals(targets.toString(), 2, targets.size());
    assertTrue(targets.stream().anyMatch(target -> header.getVirtualFile().equals(target.file())));
    assertTrue(targets.stream().allMatch(target -> target.icon() != null));
  }

  public void testLongNameSelectsOneOverload() {
    var file = (PsiJavaFile) myFixture.addFileToProject("fixture/Overloaded.java", """
        package fixture;
        class Overloaded {
          native void run(boolean enabled);
          native void run(boolean enabled, java.lang.String label);
        }
        """);
    assertEquals(
        "Java_fixture_Overloaded_run__ZLjava_lang_String_2",
        JniNames.forMethod(file.getClasses()[0].getMethods()[1]).get(1));

    var result = new JniNavigationResolver(getProject())
        .findJavaTargets("Java_fixture_Overloaded_run__ZLjava_lang_String_2");

    assertEquals(1, result.targets().size());
    var target = (PsiMethod) result.targets().getFirst().element();
    assertNotNull(target);
    assertEquals(2, target.getParameterList().getParametersCount());
  }

  public void testGoToImplementationFindsPrivateNativeMethodTarget() {
    var javaFile = (PsiJavaFile) myFixture.addFileToProject("fixture/Native.java", """
        package fixture;
        class Native { private native int readBytes(byte[] bytes, int offset, int length); }
        """);
    var nativeFile = myFixture.addFileToProject("native/Native.c", """
        int Java_fixture_Native_readBytes(JNIEnv *env, jobject self, jbyteArray bytes) { return 0; }
        """);
    var method = javaFile.getClasses()[0].getMethods()[0];
    int methodOffset = method.getNameIdentifier().getTextOffset();
    myFixture.configureFromExistingVirtualFile(javaFile.getVirtualFile());
    myFixture.getEditor().getCaretModel().moveToOffset(methodOffset);

    var data = new GotoImplementationHandler()
        .getSourceAndTargetElements(myFixture.getEditor(), myFixture.getFile());

    assertNotNull(data);
    assertEquals(1, data.targets.length);
    assertEquals(nativeFile, data.targets[0].getContainingFile());
  }

  public void testDefinitionSearchFindsNativeTargetOutsideJavaSearchScope() {
    var javaFile = (PsiJavaFile) myFixture.addFileToProject("fixture/Native.java", """
        package fixture;
        class Native { private native int read0(); }
        """);
    var nativeFile = myFixture.addFileToProject("native/Native.c", """
        int Java_fixture_Native_read0(JNIEnv *env, jobject self) { return 0; }
        """);
    var method = javaFile.getClasses()[0].getMethods()[0];
    var parameters = new DefinitionsScopedSearch.SearchParameters(
        method,
        GlobalSearchScope.fileScope(getProject(), javaFile.getVirtualFile()),
        true);
    var targets = new ArrayList<PsiElement>();

    assertTrue(new JniDefinitionsSearcher().execute(parameters, targets::add));
    assertEquals(1, targets.size());
    assertEquals(nativeFile, targets.getFirst().getContainingFile());
  }

  public void testJavaCandidateRendersProjectModuleOrigin() {
    myFixture.addFileToProject("fixture/Native.java", """
        package fixture;
        class Native { private native int read0(); }
        """);

    var targets = new JniNavigationResolver(getProject())
        .findJavaTargets("Java_fixture_Native_read0")
        .targets();

    assertEquals(1, targets.size());
    var target = targets.getFirst();
    assertNotNull(target.icon());
    assertNotNull(target.origin());
    assertEquals(getModule().getName(), target.origin().label());
    assertNotNull(target.origin().icon());

    var rendered = JniNavigationController.targetRenderer()
        .getListCellRendererComponent(new JList<>(), target, 0, false, false);
    var panel = assertInstanceOf(rendered, JPanel.class);
    assertEquals(UIUtil.getListCellPadding(), panel.getBorder().getBorderInsets(panel));
    assertTrue(List.of(panel.getComponents()).stream()
        .filter(SimpleColoredComponent.class::isInstance)
        .map(SimpleColoredComponent.class::cast)
        .anyMatch(component -> target.origin().icon().equals(component.getIcon())
            && target.origin().label().contentEquals(component.getCharSequence(false))));
    assertTrue(List.of(panel.getComponents()).stream()
        .filter(SimpleColoredComponent.class::isInstance)
        .map(SimpleColoredComponent.class::cast)
        .allMatch(component -> new Insets(0, 0, 0, 0).equals(component.getIpad())));
  }

  public void testJavaGutterUsesImplementationStyleTooltip() {
    var javaFile = (PsiJavaFile) myFixture.addFileToProject("fixture/Native.java", """
        package fixture;
        class Native { private native int readBytes(byte[] bytes, int offset, int length); }
        """);
    myFixture.addFileToProject("native/Native.c", """
        int Java_fixture_Native_readBytes(JNIEnv *env, jobject self, jbyteArray bytes) { return 0; }
        """);
    var method = javaFile.getClasses()[0].getMethods()[0];

    var marker = javaMarker(method);

    assertNotNull(marker);
    String tooltip = marker.getLineMarkerTooltip();
    assertNotNull(tooltip);
    assertTrue(tooltip, tooltip.contains("Has JNI candidate in"));
    assertTrue(tooltip, tooltip.contains("Native.c"));
    assertTrue(tooltip, tooltip.contains("navigate"));
  }

  public void testJavaGutterIsAbsentWithoutNativeCandidate() {
    var javaFile = (PsiJavaFile) myFixture.addFileToProject("fixture/Native.java", """
        package fixture;
        class Native { private native int fake(); }
        """);

    assertNull(javaMarker(javaFile.getClasses()[0].getMethods()[0]));
  }

  public void testNativeGutterUsesImplementationStyleTooltip() {
    myFixture.addFileToProject("fixture/Native.java", """
        package fixture;
        class Native { private native int read0(); }
        """);

    String tooltip = NativeJniLineMarkerProvider.tooltip(
        getProject(), "Java_fixture_Native_read0");

    assertTrue(tooltip, tooltip.contains("Has Java native declaration in"));
    assertTrue(tooltip, tooltip.contains("Native"));
    assertTrue(
        tooltip,
        tooltip.contains(KeymapUtil.getFirstKeyboardShortcutText("GotoSuperMethod")));
    assertEquals(
        KeymapUtil.getFirstKeyboardShortcutText("GotoSuperMethod"),
        KeymapUtil.getFirstKeyboardShortcutText("JavaNativeNavigator.NavigateFromJni"));
  }

  public void testNativeGoToSuperNavigatesToJavaMethod() {
    var javaFile = (PsiJavaFile) myFixture.addFileToProject("fixture/Native.java", """
        package fixture;
        class Native { private native int read0(); }
        """);
    var nativeFile = myFixture.addFileToProject("native/Native.c", """
        int Java_fixture_Native_read0(JNIEnv *env, jobject self) { return 0; }
        """);
    var headerFile = myFixture.addFileToProject("native/fixture_Native.h", """
        JNIEXPORT jint JNICALL Java_fixture_Native_read0(JNIEnv *, jobject);
        """);

    assertGotoSuperNavigatesToJava(nativeFile, javaFile);
    assertGotoSuperNavigatesToJava(headerFile, javaFile);
  }

  public void testJavaGutterClickNavigatesToNativeTarget() {
    var javaFile = (PsiJavaFile) myFixture.addFileToProject("fixture/Native.java", """
        package fixture;
        class Native { private native int read0(); }
        """);
    var nativeFile = myFixture.addFileToProject("native/Native.c", """
        int Java_fixture_Native_read0(JNIEnv *env, jobject self) { return 0; }
        """);
    var method = javaFile.getClasses()[0].getMethods()[0];
    var marker = javaMarker(method);
    myFixture.configureFromExistingVirtualFile(javaFile.getVirtualFile());

    assertNotNull(marker);
    assertNotNull(marker.getNavigationHandler());
    var component = myFixture.getEditor().getContentComponent();
    marker.getNavigationHandler().navigate(
        new MouseEvent(component, MouseEvent.MOUSE_CLICKED, 0, 0, 0, 0, 1, false),
        marker.getElement());
    PlatformTestUtil.waitWithEventsDispatching(
        "JNI gutter navigation did not open the native target",
        () -> FileEditorManager.getInstance(getProject()).getSelectedFiles().length != 0
            && nativeFile.getVirtualFile().equals(
                FileEditorManager.getInstance(getProject()).getSelectedFiles()[0]),
        5);
    assertEquals(
        nativeFile.getVirtualFile(),
        FileEditorManager.getInstance(getProject()).getSelectedFiles()[0]);
  }

  public void testUnsavedNativeAdditionIsFoundAndStaleOffsetIsRejected() {
    var javaFile = (PsiJavaFile) myFixture.addFileToProject("fixture/Native.java", """
        package fixture;
        class Native { native void added(); }
        """);
    var nativeFile = myFixture.addFileToProject("native/Native.c", "/* initially empty */\n");
    var document = PsiDocumentManager.getInstance(getProject()).getDocument(nativeFile);
    assertNotNull(document);
    WriteCommandAction.runWriteCommandAction(
        getProject(),
        () -> document.insertString(document.getTextLength(), "void Java_fixture_Native_added(void) {}\n"));

    var result = new JniNavigationResolver(getProject())
        .findNativeTargets(javaFile.getClasses()[0].getMethods()[0]);

    assertEquals(1, result.targets().size());
    var target = result.targets().getFirst();
    assertTrue(target.isValid());
    WriteCommandAction.runWriteCommandAction(getProject(), () -> document.insertString(0, "\n"));
    assertFalse(target.isValid());
  }

  @SuppressWarnings("unchecked")
  private static LineMarkerInfo<PsiElement> javaMarker(PsiMethod method) {
    var markers = new ArrayList<LineMarkerInfo<?>>();
    new JavaJniLineMarkerProvider().collectSlowLineMarkers(
        List.of(method.getNameIdentifier()), markers);
    assertTrue(markers.size() <= 1);
    return markers.isEmpty() ? null : (LineMarkerInfo<PsiElement>) markers.getFirst();
  }

  private void assertGotoSuperNavigatesToJava(
      PsiElement source,
      PsiElement javaTarget) {
    myFixture.configureFromExistingVirtualFile(source.getContainingFile().getVirtualFile());
    int offset = myFixture.getEditor().getDocument().getText().indexOf("Java_fixture_Native_read0");
    myFixture.getEditor().getCaretModel().moveToOffset(offset);
    NativeJniGotoSuperAction.navigate(
        getProject(), myFixture.getEditor(), myFixture.getFile());

    PlatformTestUtil.waitWithEventsDispatching(
        "Go to Super did not open the Java native declaration",
        () -> javaTarget.getContainingFile().getVirtualFile().equals(
            FileEditorManager.getInstance(getProject()).getSelectedFiles()[0]),
        5);
    assertEquals(
        javaTarget.getContainingFile().getVirtualFile(),
        FileEditorManager.getInstance(getProject()).getSelectedFiles()[0]);
  }
}
