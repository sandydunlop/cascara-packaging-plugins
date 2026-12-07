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

public interface CascaraPackagingExtension {
    ListProperty<String> getModules();
    RegularFileProperty getIcon();
    Property<String> getCopyright();
    Property<String> getPublisher();
    RegularFileProperty getFileAssociations();
}


