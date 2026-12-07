package io.github.qishr.cascara.meta.packaging;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import org.gradle.api.Project;
import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.provider.ListProperty;
import org.gradle.api.provider.Property;
import org.gradle.process.CommandLineArgumentProvider;
import org.gradlex.javamodule.packaging.JavaModulePackagingExtension;

public final class SharedPackagingSupport {
    private SharedPackagingSupport() {}

    public static void configureCommon(Project project, CascaraPackagingExtension ext) {
        project.getPluginManager().apply("org.gradlex.java-module-packaging");
        JavaModulePackagingExtension jpkg = project.getExtensions().getByType(JavaModulePackagingExtension.class);

        ext.getPublisher().convention("qishr.github.io");
        ext.getFileAssociations().convention(
            project.getLayout().getProjectDirectory().file("src/main/jpackage/macos/file-assoc.properties")
        );

        jpkg.getVendor().convention(ext.getPublisher());
        jpkg.getJlinkOptions().addAll(
            "--strip-debug",
            "--no-header-files",
            "--no-man-pages",
            "--ignore-signing-information"
        );

        project.afterEvaluate(p -> jpkg.getAddModules().addAll(ext.getModules().getOrElse(List.of())));
    }
}