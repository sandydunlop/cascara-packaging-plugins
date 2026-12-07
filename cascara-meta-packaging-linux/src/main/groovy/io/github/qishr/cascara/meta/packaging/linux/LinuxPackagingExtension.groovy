package io.github.qishr.cascara.meta.packaging.linux

import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.ListProperty

interface LinuxPackagingExtension {
    RegularFileProperty getIcon()
    ListProperty<String> getModules()
    ListProperty<String> getPackageTypes()
    ListProperty<String> getExtraOptions()
}