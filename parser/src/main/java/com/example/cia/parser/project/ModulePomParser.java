package com.example.cia.parser.project;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.xml.sax.SAXException;

/**
 * 读取模块 POM 文件，抽取 groupId、artifactId、packaging 等信息。
 */
public final class ModulePomParser {

    private static final Logger LOGGER = LoggerFactory.getLogger(ModulePomParser.class);

    private ModulePomParser() {
    }

    public static ModuleCoordinates parseCoordinates(final Path pomPath) {
        if (!Files.isRegularFile(pomPath)) {
            LOGGER.warn("模块 POM 不存在：{}", pomPath);
            return null;
        }
        try {
            final DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", false);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            final DocumentBuilder builder = factory.newDocumentBuilder();
            final Document document = builder.parse(pomPath.toFile());
            final Element project = document.getDocumentElement();
            final String artifactId = resolveArtifactId(project);
            if (artifactId == null || artifactId.isEmpty()) {
                LOGGER.warn("未能在 POM 中解析 artifactId：{}", pomPath);
                return null;
            }
            final String groupId = resolveGroupId(project);
            final String packaging = resolvePackaging(project);
            final String version = resolveVersion(project);
            return new ModuleCoordinates(groupId, artifactId, packaging, version);
        } catch (ParserConfigurationException | IOException | SAXException exception) {
            LOGGER.warn("解析 POM 失败：{}", pomPath, exception);
            return null;
        }
    }

    private static String resolveArtifactId(final Element project) {
        final String direct = getDirectChildText(project, "artifactId");
        if (direct != null && !direct.isEmpty()) {
            return direct;
        }
        final Node parentNode = project.getElementsByTagName("parent").getLength() > 0
            ? project.getElementsByTagName("parent").item(0) : null;
        if (parentNode instanceof Element) {
            final String parentArtifact = getDirectChildText((Element) parentNode, "artifactId");
            if (parentArtifact != null && !parentArtifact.isEmpty()) {
                return parentArtifact;
            }
        }
        return null;
    }

    private static String resolveGroupId(final Element project) {
        final String direct = getDirectChildText(project, "groupId");
        if (direct != null && !direct.isEmpty()) {
            return direct;
        }
        final Node parentNode = project.getElementsByTagName("parent").getLength() > 0
            ? project.getElementsByTagName("parent").item(0) : null;
        if (parentNode instanceof Element) {
            return getDirectChildText((Element) parentNode, "groupId");
        }
        return null;
    }

    private static String resolvePackaging(final Element project) {
        final String packaging = getDirectChildText(project, "packaging");
        return packaging == null || packaging.isEmpty() ? "jar" : packaging;
    }

    private static String resolveVersion(final Element project) {
        final String direct = getDirectChildText(project, "version");
        if (direct != null && !direct.isEmpty()) {
            return direct;
        }
        final Node parentNode = project.getElementsByTagName("parent").getLength() > 0
            ? project.getElementsByTagName("parent").item(0) : null;
        if (parentNode instanceof Element) {
            final String parentVersion = getDirectChildText((Element) parentNode, "version");
            if (parentVersion != null && !parentVersion.isEmpty()) {
                return parentVersion;
            }
        }
        return null;
    }

    private static String getDirectChildText(final Element parent, final String tagName) {
        final org.w3c.dom.NodeList list = parent.getElementsByTagName(tagName);
        for (int i = 0; i < list.getLength(); i++) {
            final Node node = list.item(i);
            if (node.getParentNode() == parent) {
                return node.getTextContent().trim();
            }
        }
        return null;
    }
}
