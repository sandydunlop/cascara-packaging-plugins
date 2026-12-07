package io.github.qishr.cascara.meta.packaging.macos;

import org.gradle.process.ExecOperations;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.w3c.dom.DocumentType;

import javax.inject.Inject;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public abstract class InfoPlistPatcher {
    private final ExecOperations execOperations;

    @Inject
    public InfoPlistPatcher(ExecOperations execOperations) {
        this.execOperations = execOperations;
    }

    public void patch(
        File plistFile,
        String bundleDisplayName,
        String categoryType,
        String microphoneUsage,
        String docName,
        String docRole,
        String docExt,
        List<Map<String,Object>> customDocTypes,
        List<Map<String,Object>> exportedTypes,
        List<Map<String,Object>> urlTypes
    ) throws Exception {
        // 1. Scalar keys via PlistBuddy
        List<String> args = new ArrayList<>();
        args.add("/usr/libexec/PlistBuddy");

        if (bundleDisplayName != null && !bundleDisplayName.isBlank()) {
            args.add("-c");
            args.add("Set :CFBundleName \"" + escapePlistBuddy(bundleDisplayName) + "\"");
        }

        // if (categoryType != null && !categoryType.isBlank()) {
        //     args.add("-c");
        //     args.add("Delete :LSApplicationCategoryType");
        //     args.add("-c");
        //     args.add("Add :LSApplicationCategoryType string \"${escapePlistBuddy(categoryType)}\"")
        // }
        if (categoryType != null && !categoryType.isBlank()) {
            args.add("-c");
            args.add("Delete :LSApplicationCategoryType");
            args.add("-c");
            args.add("Add :LSApplicationCategoryType string \"" + escapePlistBuddy(categoryType) + "\"");
            args.add("-c");
            args.add("Set :LSApplicationCategoryType \"" + escapePlistBuddy(categoryType) + "\"");
        }

        if (microphoneUsage != null && !microphoneUsage.isBlank()) {
            args.add("-c");
            args.add("Add :NSMicrophoneUsageDescription string \"" + escapePlistBuddy(microphoneUsage) + "\"");
            args.add("-c");
            args.add("Set :NSMicrophoneUsageDescription \"" + escapePlistBuddy(microphoneUsage) + "\"");
        }
        args.add(plistFile.getAbsolutePath());

        execOperations.exec(spec -> {
            spec.setIgnoreExitValue(true);
            spec.commandLine(args);
        });

        // 2. Structured array keys via XML DOM on top-level <dict>
        DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
        dbf.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
        Document doc = dbf.newDocumentBuilder().parse(plistFile);

        Element rootDict = findRootDict(doc);
        if (rootDict == null) {
            return;
        }

        List<Map<String,Object>> resolvedDocTypes = (customDocTypes != null && !customDocTypes.isEmpty())
            ? customDocTypes
            : defaultDocType(docName, docRole, docExt);

        if (resolvedDocTypes != null && !resolvedDocTypes.isEmpty()) {
            replaceKeyWithArrayOfDicts(doc, rootDict, "CFBundleDocumentTypes", resolvedDocTypes);
        }
        if (exportedTypes != null && !exportedTypes.isEmpty()) {
            replaceKeyWithArrayOfDicts(doc, rootDict, "UTExportedTypeDeclarations", exportedTypes);
        }
        if (urlTypes != null && !urlTypes.isEmpty()) {
            replaceKeyWithArrayOfDicts(doc, rootDict, "CFBundleURLTypes", urlTypes);
        }

        Transformer transformer = TransformerFactory.newInstance().newTransformer();
        transformer.setOutputProperty(OutputKeys.INDENT, "yes");
        transformer.setOutputProperty(OutputKeys.ENCODING, "UTF-8");
        Node docTypeNode = doc.getDoctype();
        if (docTypeNode instanceof DocumentType docType) {
            if (docType.getPublicId() != null) {
                transformer.setOutputProperty(OutputKeys.DOCTYPE_PUBLIC, docType.getPublicId());
            }
            if (docType.getSystemId() != null) {
                transformer.setOutputProperty(OutputKeys.DOCTYPE_SYSTEM, docType.getSystemId());
            }
        }
        transformer.transform(new DOMSource(doc), new StreamResult(plistFile));
    }

    private static List<Map<String,Object>> defaultDocType(String name, String role, String ext) {
        if (name == null || ext == null) {
            return List.of();
        }
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("CFBundleTypeName", name);
        entry.put("CFBundleTypeRole", role != null ? role : "Editor");
        entry.put("CFBundleTypeExtensions", List.of(ext));
        return List.of(entry);
    }

    private static Element findRootDict(Document doc) {
        NodeList plistNodes = doc.getElementsByTagName("plist");
        if (plistNodes.getLength() == 0) {
            return null;
        }
        NodeList children = plistNodes.item(0).getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            if (children.item(i) instanceof Element el && "dict".equals(el.getTagName())) {
                return el;
            }
        }
        return null;
    }

    private static void replaceKeyWithArrayOfDicts(
        Document doc,
        Element rootDict,
        String keyName,
        List<Map<String,Object>> items
    ) {
        removeExistingKeyAndValue(rootDict, keyName);

        Element keyEl = doc.createElement("key");
        keyEl.setTextContent(keyName);
        rootDict.appendChild(keyEl);

        Element arrayEl = doc.createElement("array");
        for (Map<String, Object> map : items) {
            arrayEl.appendChild(buildDictElement(doc, map));
        }
        rootDict.appendChild(arrayEl);
    }

    @SuppressWarnings("unchecked")
    private static Element buildDictElement(Document doc, Map<String, Object> map) {
        Element dictEl = doc.createElement("dict");
        for (Map.Entry<String, Object> entry : map.entrySet()) {
            Element k = doc.createElement("key");
            k.setTextContent(entry.getKey());
            dictEl.appendChild(k);

            Object val = entry.getValue();
            if (val instanceof List<?> list) {
                Element arr = doc.createElement("array");
                for (Object item : list) {
                    if (item instanceof Map<?, ?> m) {
                        arr.appendChild(buildDictElement(doc, (Map<String, Object>) m));
                    } else if (item != null) {
                        Element s = doc.createElement("string");
                        s.setTextContent(item.toString());
                        arr.appendChild(s);
                    }
                }
                dictEl.appendChild(arr);
            } else if (val instanceof Map<?, ?> m) {
                dictEl.appendChild(buildDictElement(doc, (Map<String, Object>) m));
            } else if (val instanceof Boolean b) {
                dictEl.appendChild(doc.createElement(b ? "true" : "false"));
            } else if (val != null) {
                Element s = doc.createElement("string");
                s.setTextContent(val.toString());
                dictEl.appendChild(s);
            }
        }
        return dictEl;
    }

    private static void removeExistingKeyAndValue(Element dict, String keyName) {
        NodeList children = dict.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node n = children.item(i);
            if (n instanceof Element el && "key".equals(el.getTagName()) && keyName.equals(el.getTextContent())) {
                Node next = n.getNextSibling();
                while (next != null && !(next instanceof Element)) {
                    Node temp = next.getNextSibling();
                    dict.removeChild(next);
                    next = temp;
                }
                if (next != null) {
                    dict.removeChild(next);
                }
                dict.removeChild(n);
                break;
            }
        }
    }

    private static String escapePlistBuddy(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}