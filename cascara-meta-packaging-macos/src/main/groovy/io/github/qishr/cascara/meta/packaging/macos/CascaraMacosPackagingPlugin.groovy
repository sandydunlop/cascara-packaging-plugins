package io.github.qishr.cascara.meta.packaging.macos

import io.github.qishr.cascara.meta.packaging.CascaraPackagingExtension
import io.github.qishr.cascara.meta.packaging.PackagingArgsProvider
import io.github.qishr.cascara.meta.packaging.SharedPackagingSupport
import io.github.qishr.cascara.meta.packaging.macos.InfoPlistPatcher

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.tasks.Exec
import org.gradlex.javamodule.packaging.JavaModulePackagingExtension

import javax.inject.Inject
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.process.ExecOperations

class CascaraMacosPackagingPlugin implements Plugin<Project> {

    public interface Extension {
        Property<String> getBundleDisplayName();
        Property<String> getDocumentTypeName();
        Property<String> getDocumentTypeRole();
        Property<String> getDocumentTypeExtension();
        RegularFileProperty getFileAssociations();
    }

    public abstract static class PlistPatcher {
        private final ExecOperations execOperations;

        @Inject
        public PlistPatcher(ExecOperations execOperations) {
            this.execOperations = execOperations;
        }

        public void patch(File plist, String displayName, String docName, String role, String ext) {
            execOperations.exec(spec -> spec.commandLine(
                "/usr/libexec/PlistBuddy",
                "-c", "Set :CFBundleName \"" + displayName + "\"",
                "-c", "Delete :CFBundleDocumentTypes",
                "-c", "Add :CFBundleDocumentTypes array",
                "-c", "Add :CFBundleDocumentTypes:0 dict",
                "-c", "Add :CFBundleDocumentTypes:0:CFBundleTypeName string \"" + docName + "\"",
                "-c", "Add :CFBundleDocumentTypes:0:CFBundleTypeRole string \"" + role + "\"",
                "-c", "Add :CFBundleDocumentTypes:0:CFBundleTypeExtensions array",
                "-c", "Add :CFBundleDocumentTypes:0:CFBundleTypeExtensions:0 string \"" + ext + "\"",
                plist.getAbsolutePath()
            ));
        }
    }

    @Override
    void apply(Project project) {

        project.pluginManager.apply 'org.gradlex.java-module-packaging'

        // 1. Create the shared extension and apply common jpackage/jlink setup
        def sharedExt = project.extensions.create('cascaraPackaging', CascaraPackagingExtension)
        SharedPackagingSupport.configureCommon(project, sharedExt)

        // 2. Create the macOS-specific extension
        def jpkg = project.extensions.getByType(JavaModulePackagingExtension)
        def macosExt = project.extensions.create('macosPackaging', MacosPackagingExtension)

        macosExt.bundleDisplayName.convention(jpkg.applicationName)
        macosExt.documentTypeName.convention('Demo File')
        macosExt.documentTypeRole.convention('Editor')
        macosExt.documentTypeExtension.convention('txt')

        macosExt.icon.convention(
            project.layout.projectDirectory.file('src/main/jpackage/macos/AppIcon.icns')
        )


        def projectVersion = project.version?.toString()
        def hasExplicitVersion = projectVersion && projectVersion != 'unspecified'
        jpkg.applicationVersion.convention(hasExplicitVersion ? projectVersion : '1.0.0')





        def fileFlagsProvider = project.provider {
            def args = []

            if (sharedExt.fileAssociations.isPresent()) {
                def assoc = sharedExt.fileAssociations.get().asFile
                if (assoc.exists()) {
                    args.add('--file-associations')
                    args.add(assoc.absolutePath)
                }
            }

            // if (sharedExt.icon.isPresent()) {
            //     def iconFile = sharedExt.icon.get().asFile
            //     if (iconFile.exists()) {
            //         args.add('--icon')
            //         args.add(iconFile.absolutePath)
            //     }
            // }

            def resolvedIcon = macosExt.icon.isPresent() ? macosExt.icon.get().asFile : null
            if ((resolvedIcon == null || !resolvedIcon.exists()) && sharedExt.icon.isPresent()) {
                resolvedIcon = sharedExt.icon.get().asFile
            }
            if (resolvedIcon != null && resolvedIcon.exists()) {
                args.add('--icon')
                args.add(resolvedIcon.absolutePath)
            }

            return args
        }



        jpkg.targetsWithOs('macos') { target ->
            target.singleStepPackaging = true
            target.packageTypes = ['app-image']
            target.options.addAll(fileFlagsProvider)
            target.options.addAll(
                '--java-options', '-Dapple.laf.useScreenMenuBar=true',
                '--java-options', '-Dcom.apple.macos.use-file-dialog-packages=true',
                '--java-options', '-Djava.awt.headless=false',
                '--java-options', '-Dcom.apple.eawt.CocoaComponent.CompatibilityMode=false',
                '--java-options', '-Dglass.accessible.force=false',
                '--java-options', '--enable-native-access=com.sun.jna',
                '--java-options', '--add-reads=com.sun.jna=java.logging'
            )
        }



        // // 3. Configure the macOS jpackage target using the lazy PackagingArgsProvider
        // jpkg.targetsWithOs('macos') { target ->
        //     target.singleStepPackaging = true
        //     target.packageTypes = ['app-image']
        //     // target.optionProviders.add(
        //     //     new PackagingArgsProvider(sharedExt.fileAssociations, sharedExt.icon)
        //     // )
        //     target.options.addAll(
        //         PackagingArgsProvider.asProvider(project, sharedExt.fileAssociations, sharedExt.icon)
        //     )
        //     target.options.addAll(
        //         '--java-options', '-Dapple.laf.useScreenMenuBar=true',
        //         '--java-options', '-Dcom.apple.macos.use-file-dialog-packages=true',
        //         '--java-options', '-Djava.awt.headless=false',
        //         '--java-options', '-Dcom.apple.eawt.CocoaComponent.CompatibilityMode=false',
        //         '--java-options', '-Dglass.accessible.force=false',
        //         '--java-options', '--enable-native-access=com.sun.jna',
        //         '--java-options', '--add-reads=com.sun.jna=java.logging'
        //     )
        // }

        // 4. Patch Contents/Info.plist after jpackageMacos runs
        def patcher = project.objects.newInstance(InfoPlistPatcher)
        def buildDir = project.layout.buildDirectory

        project.tasks.matching { it.name == 'jpackageMacos' }.configureEach { task ->
            task.doLast {
                def appBundle = new File(
                    buildDir.dir('packages/macos').get().asFile,
                    "${jpkg.applicationName.get()}.app"
                )
                def plist = new File(appBundle, 'Contents/Info.plist')
                if (plist.exists()) {
                    patcher.patch(
                        plist,
                        macosExt.bundleDisplayName.getOrNull(),
                        macosExt.applicationCategoryType.getOrNull(),
                        macosExt.microphoneUsageDescription.getOrNull(),
                        macosExt.documentTypeName.getOrNull(),
                        macosExt.documentTypeRole.getOrNull(),
                        macosExt.documentTypeExtension.getOrNull(),
                        macosExt.documentTypes.getOrElse([]),
                        macosExt.exportedTypeDeclarations.getOrElse([]),
                        macosExt.urlTypes.getOrElse([])
                    )
                }
            }
        }

        // 5. Ad-hoc sign the .app bundle

        def signMacosApp = project.tasks.register('signMacosApp', Exec) { execTask ->
            execTask.dependsOn('jpackageMacos')

            def appBundleProvider = project.provider {
                new File(
                    buildDir.dir('packages/macos').get().asFile,
                    "${jpkg.applicationName.get()}.app"
                )
            }

            execTask.onlyIf { appBundleProvider.get().exists() }

            execTask.doFirst {
                def appBundle = appBundleProvider.get()
                execTask.commandLine('codesign', '--force', '--deep', '--sign', '-', appBundle.absolutePath)
            }
        }

        // def signMacosApp = project.tasks.register('signMacosApp', Exec) { execTask ->
        //     execTask.dependsOn('jpackageMacos')
        //     execTask.doFirst {
        //         def appBundle = new File(
        //             buildDir.dir('packages/macos').get().asFile,
        //             "${jpkg.applicationName.get()}.app"
        //         )
        //         execTask.onlyIf { appBundle.exists() }
        //         execTask.commandLine('codesign', '--force', '--deep', '--sign', '-', appBundle.getAbsolutePath())
        //     }
        // }

        project.tasks.matching { it.name == 'jpackage' }.configureEach {
            it.dependsOn(signMacosApp)
        }
    }
}





// package io.github.qishr.cascara.meta.packaging.macos;

// import org.gradle.api.Plugin;
// import org.gradle.api.Project;
// import org.gradle.api.file.DirectoryProperty;
// import org.gradle.api.file.RegularFileProperty;
// import org.gradle.api.provider.Property;
// import org.gradle.api.tasks.Exec;
// import org.gradle.process.ExecOperations;
// import org.gradlex.javamodule.packaging.JavaModulePackagingExtension;

// import javax.inject.Inject;
// import java.io.File;
// import java.util.List;

// public class CascaraMacosPackagingPlugin implements Plugin<Project> {

//     public interface Extension {
//         Property<String> getBundleDisplayName();
//         Property<String> getDocumentTypeName();
//         Property<String> getDocumentTypeRole();
//         Property<String> getDocumentTypeExtension();
//         RegularFileProperty getFileAssociations();
//     }

//     public abstract static class PlistPatcher {
//         private final ExecOperations execOperations;

//         @Inject
//         public PlistPatcher(ExecOperations execOperations) {
//             this.execOperations = execOperations;
//         }

//         public void patch(File plist, String displayName, String docName, String role, String ext) {
//             execOperations.exec(spec -> spec.commandLine(
//                 "/usr/libexec/PlistBuddy",
//                 "-c", "Set :CFBundleName \"" + displayName + "\"",
//                 "-c", "Delete :CFBundleDocumentTypes",
//                 "-c", "Add :CFBundleDocumentTypes array",
//                 "-c", "Add :CFBundleDocumentTypes:0 dict",
//                 "-c", "Add :CFBundleDocumentTypes:0:CFBundleTypeName string \"" + docName + "\"",
//                 "-c", "Add :CFBundleDocumentTypes:0:CFBundleTypeRole string \"" + role + "\"",
//                 "-c", "Add :CFBundleDocumentTypes:0:CFBundleTypeExtensions array",
//                 "-c", "Add :CFBundleDocumentTypes:0:CFBundleTypeExtensions:0 string \"" + ext + "\"",
//                 plist.getAbsolutePath()
//             ));
//         }
//     }

//     @Override
//     public void apply(Project project) {
//         project.getPluginManager().apply("org.gradlex.java-module-packaging");

//         var jpkg = project.getExtensions().getByType(JavaModulePackagingExtension.class);
//         var ext = project.getExtensions().create("macosPackaging", Extension.class);

//         ext.getBundleDisplayName().convention(jpkg.getApplicationName());
//         ext.getDocumentTypeName().convention("Demo File");
//         ext.getDocumentTypeRole().convention("Editor");
//         ext.getDocumentTypeExtension().convention("txt");
//         ext.getFileAssociations().convention(
//             project.getLayout().getProjectDirectory().file("src/main/jpackage/macos/file-assoc.properties")
//         );

//         jpkg.getVendor().convention("qishr.github.io");
//         jpkg.getJlinkOptions().addAll(
//             "--strip-debug",
//             "--no-header-files",
//             "--no-man-pages",
//             "--ignore-signing-information"
//         );

//         jpkg.targetsWithOs("macos", target -> {
//             target.setSingleStepPackaging(true);
//             target.setPackageTypes(List.of("app-image"));
//             target.getOptions().addAll(
//                 "--java-options", "-Dapple.laf.useScreenMenuBar=true",
//                 "--java-options", "-Dcom.apple.macos.use-file-dialog-packages=true",
//                 "--java-options", "-Djava.awt.headless=false",
//                 "--java-options", "-Dcom.apple.eawt.CocoaComponent.CompatibilityMode=false",
//                 "--java-options", "-Dglass.accessible.force=false",
//                 "--java-options", "--enable-native-access=com.sun.jna",
//                 "--java-options", "--add-reads=com.sun.jna=java.logging"
//             );
//         });

//         var patcher = project.getObjects().newInstance(PlistPatcher.class);
//         DirectoryProperty buildDir = project.getLayout().getBuildDirectory();

//         project.getTasks().matching(t -> "jpackageMacos".equals(t.getName())).configureEach(task ->
//             task.doLast(t -> {
//                 File appBundle = new File(
//                     buildDir.dir("packages/macos").get().getAsFile(),
//                     jpkg.getApplicationName().get() + ".app"
//                 );
//                 File plist = new File(appBundle, "Contents/Info.plist");
//                 if (plist.exists()) {
//                     patcher.patch(
//                         plist,
//                         ext.getBundleDisplayName().get(),
//                         ext.getDocumentTypeName().get(),
//                         ext.getDocumentTypeRole().get(),
//                         ext.getDocumentTypeExtension().get()
//                     );
//                 }
//             })
//         );

//         var signMacosApp = project.getTasks().register("signMacosApp", Exec.class, execTask -> {
//             execTask.dependsOn("jpackageMacos");
//             execTask.doFirst(t -> {
//                 File appBundle = new File(
//                     buildDir.dir("packages/macos").get().getAsFile(),
//                     jpkg.getApplicationName().get() + ".app"
//                 );
//                 execTask.setOnlyIf(ignored -> appBundle.exists());
//                 execTask.commandLine("codesign", "--force", "--deep", "--sign", "-", appBundle.getAbsolutePath());
//             });
//         });

//         project.getTasks().matching(t -> "jpackage".equals(t.getName()))
//             .configureEach(task -> task.dependsOn(signMacosApp));
//     }
// }