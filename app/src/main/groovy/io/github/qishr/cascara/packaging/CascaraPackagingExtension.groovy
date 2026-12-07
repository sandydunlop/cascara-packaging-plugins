package io.github.qishr.cascara.gradle.packaging;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import org.gradle.api.Project;
import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.provider.ListProperty;
import org.gradle.api.provider.Property;
import org.gradle.process.CommandLineArgumentProvider;
import org.gradlex.javamodule.packaging.JavaModulePackagingExtension;

public interface CascaraPackagingExtension {
    ListProperty<String> getModules();
    RegularFileProperty getIcon();
    Property<String> getCopyright();
    Property<String> getPublisher();
    RegularFileProperty getFileAssociations();
}

public class PackagingArgsProvider implements CommandLineArgumentProvider {
    private final RegularFileProperty fileAssociations;
    private final RegularFileProperty icon;

    public PackagingArgsProvider(RegularFileProperty fileAssociations, RegularFileProperty icon) {
        this.fileAssociations = fileAssociations;
        this.icon = icon;
    }

    @Override
    public Iterable<String> asArguments() {
        List<String> args = new ArrayList<>();
        if (fileAssociations.isPresent()) {
            File assoc = fileAssociations.get().getAsFile();
            if (assoc.exists()) {
                args.add("--file-associations");
                args.add(assoc.getAbsolutePath());
            }
        }
        if (icon.isPresent()) {
            File iconFile = icon.get().getAsFile();
            if (iconFile.exists()) {
                args.add("--icon");
                args.add(iconFile.getAbsolutePath());
            }
        }
        return args;
    }
}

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