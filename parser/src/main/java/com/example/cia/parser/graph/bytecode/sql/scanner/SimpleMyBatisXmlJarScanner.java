package com.example.cia.parser.graph.bytecode.sql.scanner;

import com.example.cia.parser.model.ParsedSqlColumnUse;
import com.example.cia.parser.model.ParsedSqlStatement;
import com.example.cia.parser.model.SqlCrudType;
import com.example.cia.parser.service.SqlColumnUsageExtractor;
import net.sf.jsqlparser.JSQLParserException;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.statement.Statement;
import net.sf.jsqlparser.statement.Statements;
import net.sf.jsqlparser.util.TablesNamesFinder;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.regex.Pattern;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

/**
 * Simple implementation that scans a JAR for MyBatis mapper XML and indexes (namespace,id)->ParsedSqlStatement.
 */
public final class SimpleMyBatisXmlJarScanner implements MyBatisXmlJarScanner {

    private static final Pattern XML_DOCTYPE_PATTERN = Pattern.compile("(?is)<!DOCTYPE.*?>");
    private static final Pattern MYBATIS_PLACEHOLDER = Pattern.compile("#\\{[^}]+}|\\$\\{[^}]+}");

    private static final Map<String, Map<String, ParsedSqlStatement>> CACHE = new ConcurrentHashMap<>();

    private final SqlColumnUsageExtractor columnExtractor = new SqlColumnUsageExtractor();

    @Override
    public void indexJar(final Path jarPath) {
        if (jarPath == null) return;
        final String key = jarPath.toString();
        if (CACHE.containsKey(key)) return; // already indexed
        final Map<String, ParsedSqlStatement> idx = new LinkedHashMap<>();
        try (JarFile jarFile = new JarFile(jarPath.toFile())) {
            final Enumeration<JarEntry> entries = jarFile.entries();
            while (entries.hasMoreElements()) {
                final JarEntry e = entries.nextElement();
                if (e.isDirectory()) continue;
                final String name = e.getName();
                if (!name.endsWith(".xml")) continue;
                try (InputStream is = jarFile.getInputStream(e)) {
                    indexMapperXml(is, name, idx);
                } catch (Throwable ignoredEntry) {
                    // ignore single resource errors
                }
            }
        } catch (IOException ignored) {
            // ignore jar open errors
        }
        CACHE.put(key, idx);
    }

    @Override
    public Optional<ParsedSqlStatement> find(final String mapperNamespace, final String id) {
        if (mapperNamespace == null || id == null) return Optional.empty();
        for (Map<String, ParsedSqlStatement> m : CACHE.values()) {
            final ParsedSqlStatement s = m.get(key(mapperNamespace, id));
            if (s != null) return Optional.of(s);
        }
        return Optional.empty();
    }

    @Override
    public List<ParsedSqlStatement> findAllInNamespace(final String mapperNamespace) {
        final List<ParsedSqlStatement> out = new ArrayList<>();
        if (mapperNamespace == null) return out;
        for (Map<String, ParsedSqlStatement> m : CACHE.values()) {
            for (ParsedSqlStatement s : m.values()) {
                if (mapperNamespace.equals(s.getMapperNamespace())) out.add(s);
            }
        }
        return out;
    }

    private void indexMapperXml(final InputStream xmlStream, final String resourceName,
                                final Map<String, ParsedSqlStatement> idx) {
        final String xml = slurpUtf8(xmlStream);
        if (xml == null || xml.trim().isEmpty()) return;
        final String sanitized = XML_DOCTYPE_PATTERN.matcher(xml).replaceAll("");
        final Document doc = parseXmlSafe(sanitized);
        if (doc == null) return;
        final Element root = doc.getDocumentElement();
        if (root == null || !"mapper".equalsIgnoreCase(root.getTagName())) return;
        final String namespace = root.getAttribute("namespace");
        final String[] operations = {"select","insert","update","delete"};
        for (final String op : operations) {
            final NodeList nodes = doc.getElementsByTagName(op);
            for (int i = 0; i < nodes.getLength(); i++) {
                final Element el = (Element) nodes.item(i);
                if (el == null) continue;
                final String idAttr = el.getAttribute("id");
                final String rawSql = textOf(el);
                final SqlCrudType crud = crudTypeFromTag(op);
                final ParsedSqlStatement stmt = buildParsed(namespace, idAttr, rawSql, crud);
                idx.put(key(namespace, idAttr), stmt);
            }
        }
    }

    private Document parseXmlSafe(final String xml) {
        try {
            final DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            try { factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, ""); } catch (Throwable ignored) {}
            try { factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, ""); } catch (Throwable ignored) {}
            final DocumentBuilder builder = factory.newDocumentBuilder();
            return builder.parse(new InputSource(new java.io.StringReader(xml)));
        } catch (Throwable ignored) {
            return null;
        }
    }

    private String textOf(final Element element) {
        if (element == null) return "";
        String s = element.getTextContent();
        if (s == null) s = "";
        s = s.replace('\r', ' ').replace('\n', ' ');
        s = s.replaceAll("\\s+", " ").trim();
        s = MYBATIS_PLACEHOLDER.matcher(s).replaceAll("?");
        return s;
    }

    private ParsedSqlStatement buildParsed(final String namespace, final String id, final String rawSql,
                                           final SqlCrudType crudType) {
        final String identifier = (namespace == null ? "" : namespace) + "." + (id == null ? "" : id);
        final ParsedSqlStatement.Builder b = new ParsedSqlStatement.Builder()
                .identifier("mapper:" + identifier)
                .mapperNamespace(namespace)
                .mapperId(id)
                .rawSql(rawSql)
                .crudType(crudType)
                .framework("MYBATIS_XML");
        // parse tables/columns via JSqlParser, fallback silently
        try {
            final String sqlPlusSemi = rawSql == null ? "" : (rawSql.endsWith(";") ? rawSql : rawSql + ";");
            final Statements statements = CCJSqlParserUtil.parseStatements(sqlPlusSemi);
            final TablesNamesFinder finder = new TablesNamesFinder();
            for (final Statement st : statements.getStatements()) {
                for (final String t : finder.getTableList(st)) b.addTable(t);
                for (final ParsedSqlColumnUse use : columnExtractor.extractFromStatement(st)) {
                    b.addColumnUse(use.getTable(), use.getColumn(), use.getRole());
                }
            }
        } catch (JSQLParserException ignored) {
            // ignore parsing errors; leave tables/columns empty
        }
        return b.build();
    }

    private SqlCrudType crudTypeFromTag(final String tag) {
        if (tag == null) return SqlCrudType.UNKNOWN;
        final String t = tag.toLowerCase(Locale.ENGLISH);
        switch (t) {
            case "select": return SqlCrudType.READ;
            case "insert": return SqlCrudType.CREATE;
            case "update": return SqlCrudType.UPDATE;
            case "delete": return SqlCrudType.DELETE;
            default: return SqlCrudType.UNKNOWN;
        }
    }

    private String slurpUtf8(final InputStream is) {
        if (is == null) return null;
        try (BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            final StringBuilder sb = new StringBuilder();
            char[] buf = new char[4096];
            int r;
            while ((r = br.read(buf)) >= 0) sb.append(buf, 0, r);
            return sb.toString();
        } catch (IOException e) {
            return null;
        }
    }

    private String key(final String ns, final String id) {
        return (ns == null ? "" : ns) + "::" + (id == null ? "" : id);
    }
}

