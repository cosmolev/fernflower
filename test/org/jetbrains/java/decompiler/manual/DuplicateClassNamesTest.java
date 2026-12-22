// Copyright 2000-2026 JetBrains s.r.o. and contributors. Use of this source code is governed by the Apache 2.0 license.
package org.jetbrains.java.decompiler.manual;

import org.jetbrains.java.decompiler.manual.fixtures.DecompilerTestFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * An obfuscated archive can hold many entries that all declare the same class. The class tree has one node per class name,
 * so that node is processed once per entry, and each time it must start without the lambda nodes of the time before.
 * They used to pile up: every pass gave each of them a full set of lambdas of its own, and 12 entries never finished.
 */
public class DuplicateClassNamesTest {
  private static final int COPIES = 40;

  @Test
  @Timeout(value = 30, unit = TimeUnit.SECONDS, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
  public void testLambdasOfRepeatedClass() throws IOException {
    // created here and not in a setUp method, because the decompiler context belongs to the thread
    var fixture = new DecompilerTestFixture();
    fixture.setUp(Map.of());
    try {
      byte[] bytes = Files.readAllBytes(fixture.getTestDataDir().resolve("classes/pkg/TestClassLambda.class"));
      Path archive = fixture.getTempDir().resolve("duplicates.jar");
      try (var out = new ZipOutputStream(Files.newOutputStream(archive))) {
        for (int i = 0; i < COPIES; i++) {
          out.putNextEntry(new ZipEntry(entryName(i) + ".class"));
          out.write(bytes);
        }
      }

      var decompiler = fixture.getDecompiler();
      decompiler.addSource(archive.toFile());
      decompiler.decompileContext();

      Path output = fixture.getTargetDir().resolve("duplicates.jar");
      String first = Files.readString(output.resolve(entryName(0) + ".java"));
      assertTrue(first.contains("Runnable var1x = () -> System.out.println(\"hello2\" + var1);"), first);
      for (int i = 1; i < COPIES; i++) {
        assertEquals(first, Files.readString(output.resolve(entryName(i) + ".java")), entryName(i));
      }
    }
    finally {
      fixture.tearDown();
    }
  }

  private static String entryName(int index) {
    return (index == 0 ? "" : "copy" + index + "/") + "pkg/TestClassLambda";
  }
}
