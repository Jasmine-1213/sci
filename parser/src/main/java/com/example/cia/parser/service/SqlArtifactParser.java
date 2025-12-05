package com.example.cia.parser.service;

import com.example.cia.parser.config.ParsingOptions;
import com.example.cia.parser.exception.ParserException;
import com.example.cia.parser.model.ParsedSqlStatement;
import com.example.cia.parser.model.ParsedSqlColumnUse;
import com.example.cia.parser.model.SqlColumnRole;
import com.example.cia.parser.model.SqlCrudType;
import com.github.javaparser.utils.Pair;
import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import net.sf.jsqlparser.JSQLParserException;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.statement.Statement;
import net.sf.jsqlparser.statement.Statements;
import net.sf.jsqlparser.util.TablesNamesFinder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

/**
 * 解析MyBatis XML映射文件和SQL脚本文件中的SQL语句�?
 */
public class SqlArtifactParser {

    private final SqlColumnUsageExtractor columnExtractor = new SqlColumnUsageExtractor();

    private static final Logger LOGGER = LoggerFactory.getLogger(SqlArtifactParser.class);
    private static final Pattern MYBATIS_DYNAMIC_TAG = Pattern
            .compile("<[/]?(if|where|trim|set|choose|when|otherwise)[^>]*>", Pattern.CASE_INSENSITIVE);
    private static final Pattern MYBATIS_PLACEHOLDER = Pattern.compile("#\\{[^}]+}|\\$\\{[^}]+}");
    private static final Pattern XML_DOCTYPE_PATTERN = Pattern.compile("(?is)<!DOCTYPE.*?>");

    /**
     * 遍历资源目录解析所有SQL语句�?
     */
    public List<ParsedSqlStatement> parseSqlArtifacts(final ParsingOptions options) {
        final List<ParsedSqlStatement> statements = new ArrayList<>();
        if (options.getResourcesRoot() == null) {
            return statements;
        }
        try (Stream<Path> pathStream = Files.walk(options.getResourcesRoot())) {
            pathStream.filter(Files::isRegularFile)
                    .forEach(path -> {
                        if (path.toString().endsWith(".xml")) {
                            statements.addAll(parseMyBatisXml(path));
                        } else if (path.toString().endsWith(".sql")) {
                            statements.addAll(parseSqlFile(path));
                        }
                    });
        } catch (IOException ioException) {
            LOGGER.error("遍历资源目录失败: {}", options.getResourcesRoot(), ioException);
            throw new ParserException("遍历资源目录失败", ioException);
        }
        return statements;
    }

    /**
     * 解析MyBatis XML映射文件中的CRUD SQL语句�?
     */
    private List<ParsedSqlStatement> parseMyBatisXml(final Path xmlPath) {
        final List<ParsedSqlStatement> statements = new ArrayList<>();
        final Document document = readXmlDocument(xmlPath);
        if (document == null) {
            return statements;
        }
        final Element root = document.getDocumentElement();
        final String mapperNs = (root != null) ? root.getAttribute("namespace") : "";
        final String[] operations = { "select", "insert", "update", "delete" };
        for (final String operation : operations) {
            final NodeList nodes = document.getElementsByTagName(operation);
            for (int index = 0; index < nodes.getLength(); index++) {
                final Element element = (Element) nodes.item(index);
                if (element == null)
                    continue;
                final String rawSql = element.getTextContent();
                final String idAttr = element.getAttribute("id");
                final String identifier = (idAttr != null && !idAttr.isEmpty())
                        ? idAttr
                        : (xmlPath.getFileName().toString() + "#" + operation + index);
                final SqlCrudType crudType = crudTypeFromTag(operation);
                final ParsedSqlStatement.Builder builder = new ParsedSqlStatement.Builder()
                        .identifier(identifier)
                        .mapperNamespace(mapperNs)
                        .mapperId(idAttr)
                        .rawSql(rawSql)
                        .crudType(crudType).framework("MYBATIS_XML");
                resolveTables(rawSql).forEach(builder::addTable);
                final java.util.List<ParsedSqlColumnUse> colUses = resolveColumnUses(rawSql);
                builder.columnUses(colUses);
                statements.add(builder.build());
            }
        }
        return statements;
    }

    private Document readXmlDocument(final Path xmlPath) {
        final DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        try {
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", false);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            final DocumentBuilder builder = factory.newDocumentBuilder();
            final String content = new String(Files.readAllBytes(xmlPath), StandardCharsets.UTF_8);
            final String sanitized = XML_DOCTYPE_PATTERN.matcher(content).replaceAll("");
            return builder.parse(new InputSource(new StringReader(sanitized)));
        } catch (ParserConfigurationException | IOException | SAXException exception) {
            LOGGER.error("解析MyBatis XML文件失败: {}", xmlPath, exception);
            throw new ParserException("解析MyBatis XML文件失败", exception);
        }
    }

    /**
     * 解析.sql文件中的SQL语句，每个语句生成一个带序号的标识符�?
     */
    private List<ParsedSqlStatement> parseSqlFile(final Path sqlFile) {
        final List<ParsedSqlStatement> statements = new ArrayList<>();
        try {
            final String content = new String(Files.readAllBytes(sqlFile), StandardCharsets.UTF_8);
            final Statements parsedStatements = CCJSqlParserUtil.parseStatements(content);
            final int total = parsedStatements.getStatements().size();
            for (int index = 0; index < total; index++) {
                final Statement statement = parsedStatements.getStatements().get(index);
                final SqlCrudType crudType = crudTypeFromStatement(statement);
                final ParsedSqlStatement.Builder builder = new ParsedSqlStatement.Builder()
                        .identifier(sqlFile.getFileName() + "#" + index)
                        .rawSql(statement.toString())
                        .crudType(crudType)
                        .framework("MYBATIS_XML");
                final TablesNamesFinder finder = new TablesNamesFinder();
                for (final String tableName : finder.getTableList(statement)) {
                    builder.addTable(tableName);
                }
                // 处理SQL语句的列使用信息
                final java.util.List<ParsedSqlColumnUse> columnUses = columnExtractor.extractFromStatement(statement);
                builder.columnUses(columnUses);
                statements.add(builder.build());
            }
        } catch (IOException | JSQLParserException exception) {
            LOGGER.warn("解析SQL文件失败: {}", sqlFile, exception);
        }
        return statements;
    }

    private SqlCrudType crudTypeFromTag(final String tagName) {
        final String normalized = tagName.toLowerCase(Locale.ENGLISH);
        switch (normalized) {
            case "select":
                return SqlCrudType.READ;
            case "insert":
                return SqlCrudType.CREATE;
            case "update":
                return SqlCrudType.UPDATE;
            case "delete":
                return SqlCrudType.DELETE;
            default:
                return SqlCrudType.UNKNOWN;
        }
    }

    private SqlCrudType crudTypeFromStatement(final Statement statement) {
        final String className = statement.getClass().getSimpleName().toLowerCase(Locale.ENGLISH);
        if (className.contains("select")) {
            return SqlCrudType.READ;
        }
        if (className.contains("insert")) {
            return SqlCrudType.CREATE;
        }
        if (className.contains("update")) {
            return SqlCrudType.UPDATE;
        }
        if (className.contains("delete")) {
            return SqlCrudType.DELETE;
        }
        return SqlCrudType.UNKNOWN;
    }

    private List<String> resolveTables(final String rawSql) {
        final List<String> tables = new ArrayList<>();
        final Pair<String, Boolean> sanitizedSqlPair = sanitizeMyBatisSql(rawSql);
        if (!sanitizedSqlPair.b) {
            return tables;
        }
        try {
            final Statements statements = CCJSqlParserUtil.parseStatements(sanitizedSqlPair.a);
            final TablesNamesFinder finder = new TablesNamesFinder();
            for (final Statement statement : statements.getStatements()) {
                finder.getTableList(statement).forEach(tables::add);
            }
        } catch (JSQLParserException parserException) {
            LOGGER.debug("SQL语法不规范，无法提取表名: {}", rawSql, parserException);
        }
        return tables;
    }

    private Pair<String, Boolean> sanitizeMyBatisSql(final String rawSql) {
        if (rawSql == null) {
            return new Pair<>("", false);
        }
        String sanitized = MYBATIS_DYNAMIC_TAG.matcher(rawSql).replaceAll(" ");
        sanitized = sanitized.replace("<![CDATA[", "").replace("]]>", "");
        sanitized = MYBATIS_PLACEHOLDER.matcher(sanitized).replaceAll("?");
        sanitized = sanitized.replaceAll("\\s+", " ").trim();
        if (sanitized.isEmpty()) {
            return new Pair<>(sanitized, false);
        }
        if (!sanitized.endsWith(";")) {
            sanitized = sanitized + ";";
        }
        return new Pair<>(sanitized, true);
    }

    private java.util.List<com.example.cia.parser.model.ParsedSqlColumnUse> resolveColumnUses(final String rawSql) {
        final java.util.List<com.example.cia.parser.model.ParsedSqlColumnUse> uses = new java.util.ArrayList<>();
        final com.github.javaparser.utils.Pair<String, Boolean> sanitizedSqlPair = sanitizeMyBatisSql(rawSql);
        if (!sanitizedSqlPair.b) {
            return uses;
        }
        try {
            final net.sf.jsqlparser.statement.Statements statements = net.sf.jsqlparser.parser.CCJSqlParserUtil
                    .parseStatements(sanitizedSqlPair.a);
            for (final net.sf.jsqlparser.statement.Statement statement : statements.getStatements()) {
                uses.addAll(columnExtractor.extractFromStatement(statement));
            }
        } catch (net.sf.jsqlparser.JSQLParserException e) {
            // 忽略异常，返回空列表
        }
        return uses;
    }
    // Parse a single SQL artifact file (.xml or .sql). Non-target files return empty list.
    public java.util.List<com.example.cia.parser.model.ParsedSqlStatement> parseSqlArtifact(final java.nio.file.Path path) {
        final java.util.List<com.example.cia.parser.model.ParsedSqlStatement> statements = new java.util.ArrayList<>();
        if (path == null || !java.nio.file.Files.isRegularFile(path)) {
            return statements;
        }
        final String lower = path.toString().toLowerCase(java.util.Locale.ENGLISH);
        if (lower.endsWith(".xml")) {
            statements.addAll(parseMyBatisXml(path));
        } else if (lower.endsWith(".sql")) {
            statements.addAll(parseSqlFile(path));
        }
        return statements;
    }
}