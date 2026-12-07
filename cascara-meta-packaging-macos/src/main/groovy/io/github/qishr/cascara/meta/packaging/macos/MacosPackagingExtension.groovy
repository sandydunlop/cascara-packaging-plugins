package io.github.qishr.cascara.meta.packaging.macos;

import java.util.List;
import java.util.Map;

import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.provider.ListProperty;
import org.gradle.api.provider.Property;

public interface MacosPackagingExtension {
    Property<String> getBundleDisplayName();
    Property<String> getApplicationCategoryType(); // e.g., "public.app-category.utilities"
    Property<String> getMicrophoneUsageDescription(); // NSMicrophoneUsageDescription
    RegularFileProperty getIcon()

    // Single primary document type convenience (or override full list below)
    Property<String> getDocumentTypeName();
    Property<String> getDocumentTypeRole();
    Property<String> getDocumentTypeExtension();

    // Structured plist entries for complex arrays/dicts
    ListProperty<Map<String,Object>> getDocumentTypes(); // CFBundleDocumentTypes
    ListProperty<Map<String,Object>> getExportedTypeDeclarations(); // UTExportedTypeDeclarations
    ListProperty<Map<String,Object>> getUrlTypes(); // CFBundleURLTypes
}