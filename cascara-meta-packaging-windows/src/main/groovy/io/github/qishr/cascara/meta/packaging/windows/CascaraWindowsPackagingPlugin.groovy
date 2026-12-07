package io.github.qishr.cascara.meta.packaging.windows

import groovy.transform.CompileStatic
import io.github.qishr.cascara.meta.packaging.CascaraPackagingExtension
import io.github.qishr.cascara.meta.packaging.SharedPackagingSupport
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.provider.Provider
import org.gradlex.javamodule.packaging.JavaModulePackagingExtension

@CompileStatic
class CascaraWindowsPackagingPlugin implements Plugin<Project> {

    @Override
    void apply(Project project) {
        CascaraPackagingExtension sharedExt = project.extensions.create(
            'cascaraPackaging',
            CascaraPackagingExtension
        )
        SharedPackagingSupport.configureCommon(project, sharedExt)

        JavaModulePackagingExtension jpkg = project.extensions.getByType(JavaModulePackagingExtension)
        WindowsPackagingExtension winExt = project.extensions.create(
            'windowsPackaging',
            WindowsPackagingExtension
        )

        winExt.icon.convention(
            project.layout.projectDirectory.file('src/main/jpackage/windows/AppIcon.ico')
        )
        winExt.packageTypes.convention(['app-image'])
        winExt.winConsole.convention(false)
        winExt.winMenu.convention(false)
        winExt.winShortcut.convention(false)
        winExt.winDirChooser.convention(false)
        winExt.winPerUserInstall.convention(false)

        Provider<List<String>> windowsArgsProvider = project.provider {
            List<String> args = new ArrayList<String>()

            if (sharedExt.fileAssociations.isPresent()) {
                File assoc = sharedExt.fileAssociations.get().asFile
                if (assoc.exists()) {
                    args.addAll('--file-associations', assoc.absolutePath)
                }
            }

            File resolvedIcon = winExt.icon.isPresent() ? winExt.icon.get().asFile : null
            if ((resolvedIcon == null || !resolvedIcon.exists()) && sharedExt.icon.isPresent()) {
                resolvedIcon = sharedExt.icon.get().asFile
            }
            if (resolvedIcon != null && resolvedIcon.exists()) {
                args.addAll('--icon', resolvedIcon.absolutePath)
            }

            if (sharedExt.copyright.isPresent() && !sharedExt.copyright.get().isBlank()) {
                args.addAll('--copyright', sharedExt.copyright.get())
            }

            if (winExt.winConsole.getOrElse(false)) {
                args.add('--win-console')
            }
            if (winExt.winMenu.getOrElse(false)) {
                args.add('--win-menu')
            }
            if (winExt.winMenuGroup.isPresent() && !winExt.winMenuGroup.get().isBlank()) {
                args.addAll('--win-menu-group', winExt.winMenuGroup.get())
            }
            if (winExt.winShortcut.getOrElse(false)) {
                args.add('--win-shortcut')
            }
            if (winExt.winDirChooser.getOrElse(false)) {
                args.add('--win-dir-chooser')
            }
            if (winExt.winPerUserInstall.getOrElse(false)) {
                args.add('--win-per-user-install')
            }

            return (List<String>) args
        }

        jpkg.targetsWithOs('windows') { target ->
            // target.singleStepPackaging = true
            target.singleStepPackaging.set(true)
            target.packageTypes.set(winExt.packageTypes)
            target.options.addAll(windowsArgsProvider)
            target.options.addAll(winExt.extraOptions)
        }

        project.afterEvaluate {
            List<String> allModules = new ArrayList<String>()
            allModules.addAll(sharedExt.modules.getOrElse(Collections.emptyList()))
            allModules.addAll(winExt.modules.getOrElse(Collections.emptyList()))
            if (!allModules.isEmpty()) {
                jpkg.addModules.addAll(allModules)
            }

            // List<String> allModules = []
            // allModules.addAll(sharedExt.modules.getOrElse([]))
            // allModules.addAll(winExt.modules.getOrElse([]))
            // if (!allModules.isEmpty()) {
            //     jpkg.addModules.addAll(allModules)
            // }
        }
    }
}