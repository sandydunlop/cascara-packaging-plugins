package io.github.qishr.cascara.meta.packaging.windows

import groovy.transform.CompileStatic
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property

@CompileStatic
interface WindowsPackagingExtension {
    RegularFileProperty getIcon()
    ListProperty<String> getModules()
    ListProperty<String> getPackageTypes()
    ListProperty<String> getExtraOptions()

    Property<Boolean> getWinConsole()
    Property<Boolean> getWinMenu()
    Property<String> getWinMenuGroup()
    Property<Boolean> getWinShortcut()
    Property<Boolean> getWinDirChooser()
    Property<Boolean> getWinPerUserInstall()
}