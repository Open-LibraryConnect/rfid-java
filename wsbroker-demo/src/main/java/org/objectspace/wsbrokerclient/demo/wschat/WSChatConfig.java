package org.objectspace.wsbrokerclient.demo.wschat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.dataformat.toml.TomlMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.objectspace.certloader.config.CertManagerConfig;
import org.objectspace.certloader.config.DevConfig;
import org.objectspace.certloader.config.LoaderType;
import org.objectspace.certloader.config.XmlConfigParser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Configuration model for WSChat Native GUI application.
 * Parses wschat.toml or wschat.xml documents with name, wsbroker, channels, clienttls, and gui sections.
 */
public class WSChatConfig {

    private static final Logger log = LoggerFactory.getLogger(WSChatConfig.class);
    private static final TomlMapper TOML_MAPPER = (TomlMapper) new TomlMapper().registerModule(new JavaTimeModule());

    private String name = "test01";
    private String wsbroker = "https://localhost:8765";
    private List<String> channels = new ArrayList<>(List.of("all", "intern"));
    private CertManagerConfig clientTls;
    private String theme = "system";
    private int posX = 100;
    private int posY = 100;
    private int width = 1150;
    private int height = 720;
    private String configFilePath;

    public WSChatConfig() {
        // Fallback default dev TLS config
        this.clientTls = new CertManagerConfig();
        this.clientTls.setType(LoaderType.DEV);
        this.clientTls.setDev(new DevConfig());
    }

    /**
     * Loads WSChat configuration from file path (TOML or XML).
     */
    public static WSChatConfig load(String filePath) throws Exception {
        File file = null;
        if (filePath != null && !filePath.isBlank()) {
            file = new File(filePath);
        }
        if (file == null || !file.exists()) {
            String[] candidates = new String[] {
                    "wschat.toml",
                    "wschat.xml",
                    "../wschat.toml",
                    "../wschat.xml",
                    "wsbrokerclient/wschat.toml",
                    "wsbrokerclient/wschat.xml"
            };
            for (String candidatePath : candidates) {
                File candidate = new File(candidatePath);
                if (candidate.exists()) {
                    file = candidate;
                    break;
                }
            }
        }
        if (file == null || !file.exists()) {
            log.warn("Configuration file not found, using default configuration");
            WSChatConfig defaultConfig = new WSChatConfig();
            defaultConfig.setConfigFilePath(file != null ? file.getAbsolutePath() : "wschat.toml");
            return defaultConfig;
        }

        return load(file);
    }

    /**
     * Loads WSChat configuration from file (auto-detects TOML or XML).
     */
    public static WSChatConfig load(File file) throws Exception {
        String fileName = file.getName().toLowerCase();
        if (fileName.endsWith(".toml")) {
            return loadFromToml(file);
        }
        if (fileName.endsWith(".xml")) {
            return loadFromXml(file);
        }
        try {
            return loadFromToml(file);
        } catch (Exception tomlEx) {
            try {
                return loadFromXml(file);
            } catch (Exception xmlEx) {
                throw new IllegalArgumentException("Failed to parse configuration file " + file.getAbsolutePath() + " as TOML or XML", tomlEx);
            }
        }
    }

    /**
     * Loads WSChat configuration from a TOML string.
     */
    public static WSChatConfig loadFromToml(String toml) throws Exception {
        JsonNode root = TOML_MAPPER.readTree(toml);
        return parseJsonNode(root);
    }

    /**
     * Loads WSChat configuration from a TOML file.
     */
    public static WSChatConfig loadFromToml(File file) throws Exception {
        JsonNode root = TOML_MAPPER.readTree(file);
        WSChatConfig config = parseJsonNode(root);
        config.setConfigFilePath(file.getAbsolutePath());
        return config;
    }

    /**
     * Loads WSChat configuration from a TOML InputStream.
     */
    public static WSChatConfig loadFromToml(InputStream is) throws Exception {
        JsonNode root = TOML_MAPPER.readTree(is);
        return parseJsonNode(root);
    }

    /**
     * Loads WSChat configuration from XML file.
     */
    public static WSChatConfig loadFromXml(File file) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(false);
        DocumentBuilder builder = factory.newDocumentBuilder();
        Document doc = builder.parse(file);

        WSChatConfig config = parseDocument(doc);
        config.setConfigFilePath(file.getAbsolutePath());
        return config;
    }

    /**
     * Loads WSChat configuration from an InputStream (auto-detects XML / TOML).
     */
    public static WSChatConfig load(InputStream is) throws Exception {
        byte[] bytes = is.readAllBytes();
        String content = new String(bytes, StandardCharsets.UTF_8).trim();
        if (content.startsWith("<")) {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(false);
            DocumentBuilder builder = factory.newDocumentBuilder();
            Document doc = builder.parse(new ByteArrayInputStream(bytes));
            return parseDocument(doc);
        }
        return loadFromToml(content);
    }

    private static WSChatConfig parseJsonNode(JsonNode root) throws Exception {
        WSChatConfig config = new WSChatConfig();
        if (root == null || root.isNull() || root.isMissingNode()) {
            return config;
        }

        // 1. Name
        if (root.has("name") && !root.get("name").asText().isBlank()) {
            config.setName(root.get("name").asText().trim());
        }

        // 2. WSBroker Endpoint
        if (root.has("wsbroker") && !root.get("wsbroker").asText().isBlank()) {
            config.setWsbroker(root.get("wsbroker").asText().trim());
        } else if (root.has("endpoint") && !root.get("endpoint").asText().isBlank()) {
            config.setWsbroker(root.get("endpoint").asText().trim());
        } else if (root.has("url") && !root.get("url").asText().isBlank()) {
            config.setWsbroker(root.get("url").asText().trim());
        }

        // 3. Channels
        if (root.has("channels") && root.get("channels").isArray()) {
            List<String> chList = new ArrayList<>();
            for (JsonNode ch : root.get("channels")) {
                if (ch != null && !ch.asText().isBlank()) {
                    chList.add(ch.asText().trim());
                }
            }
            if (!chList.isEmpty()) {
                config.setChannels(chList);
            }
        }

        // 4. ClientTLS
        if (root.has("clienttls") || root.has("client_tls") || root.has("tls")) {
            JsonNode tlsNode = root.has("clienttls") ? root.get("clienttls")
                    : (root.has("client_tls") ? root.get("client_tls") : root.get("tls"));
            String tlsToml = TOML_MAPPER.writeValueAsString(tlsNode);
            CertManagerConfig tlsCfg = org.objectspace.certloader.CertManager.loadConfigFromToml(tlsToml);
            config.setClientTls(tlsCfg);
        }

        // 5. GUI & Window
        if (root.has("gui") || root.has("inventory")) {
            JsonNode guiNode = root.has("gui") ? root.get("gui") : root.get("inventory");
            if (guiNode.has("theme")) {
                config.setTheme(guiNode.get("theme").asText().trim().toLowerCase());
            }
            JsonNode winNode = guiNode.has("window") ? guiNode.get("window") : guiNode;
            if (winNode.has("posx") || winNode.has("pos_x")) {
                config.setPosX(winNode.has("posx") ? winNode.get("posx").asInt() : winNode.get("pos_x").asInt());
            }
            if (winNode.has("posy") || winNode.has("pos_y")) {
                config.setPosY(winNode.has("posy") ? winNode.get("posy").asInt() : winNode.get("pos_y").asInt());
            }
            if (winNode.has("width") || winNode.has("window_width")) {
                config.setWidth(winNode.has("width") ? winNode.get("width").asInt() : winNode.get("window_width").asInt());
            }
            if (winNode.has("height") || winNode.has("window_height")) {
                config.setHeight(winNode.has("height") ? winNode.get("height").asInt() : winNode.get("window_height").asInt());
            }
        }

        return config;
    }

    private static WSChatConfig parseDocument(Document doc) {
        WSChatConfig config = new WSChatConfig();
        Element root = doc.getDocumentElement();

        // 1. Name
        String nameVal = getDirectChildText(root, "name");
        if (nameVal != null && !nameVal.isBlank()) {
            config.setName(nameVal.trim());
        }

        // 2. WSBroker Endpoint
        String wsbrokerVal = getDirectChildText(root, "wsbroker", "endpoint", "url");
        if (wsbrokerVal != null && !wsbrokerVal.isBlank()) {
            config.setWsbroker(wsbrokerVal.trim());
        }

        // 3. Channels
        Element channelsElem = getDirectChildElement(root, "channels");
        if (channelsElem != null) {
            List<String> list = new ArrayList<>();
            NodeList children = channelsElem.getElementsByTagName("channel");
            for (int i = 0; i < children.getLength(); i++) {
                String ch = children.item(i).getTextContent();
                if (ch != null && !ch.isBlank()) {
                    list.add(ch.trim());
                }
            }
            if (!list.isEmpty()) {
                config.setChannels(list);
            }
        }

        // 4. ClientTLS (via certmanager XmlConfigParser)
        Element clientTlsElem = getDirectChildElement(root, "clienttls", "client_tls", "tls");
        if (clientTlsElem != null) {
            try {
                CertManagerConfig tlsCfg = XmlConfigParser.parseElement(clientTlsElem);
                config.setClientTls(tlsCfg);
            } catch (Exception e) {
                log.error("Failed to parse <clienttls> block from XML: {}", e.getMessage(), e);
            }
        }

        // 5. GUI & Window
        Element guiElem = getDirectChildElement(root, "gui", "inventory");
        if (guiElem != null) {
            String themeVal = getDirectChildText(guiElem, "theme", "ui");
            if (themeVal != null && !themeVal.isBlank()) {
                config.setTheme(themeVal.trim().toLowerCase());
            }

            Element windowElem = getDirectChildElement(guiElem, "window");
            if (windowElem != null) {
                config.setPosX(getIntChild(windowElem, "posx", config.getPosX()));
                config.setPosY(getIntChild(windowElem, "posy", config.getPosY()));
                config.setWidth(getIntChild(windowElem, "width", config.getWidth()));
                config.setHeight(getIntChild(windowElem, "height", config.getHeight()));
            }
        }

        return config;
    }

    private static String getDirectChildText(Element parent, String... tagNames) {
        Element child = getDirectChildElement(parent, tagNames);
        return child != null ? child.getTextContent() : null;
    }

    private static Element getDirectChildElement(Element parent, String... tagNames) {
        if (parent == null || tagNames == null) return null;
        for (String tagName : tagNames) {
            NodeList nl = parent.getElementsByTagName(tagName);
            if (nl.getLength() > 0) {
                return (Element) nl.item(0);
            }
        }
        return null;
    }

    private static int getIntChild(Element parent, String tagName, int defaultVal) {
        String txt = getDirectChildText(parent, tagName);
        if (txt != null && !txt.isBlank()) {
            try {
                return Integer.parseInt(txt.trim());
            } catch (NumberFormatException ignored) {}
        }
        return defaultVal;
    }

    // --- Getters & Setters ---

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getWsbroker() {
        return wsbroker;
    }

    public void setWsbroker(String wsbroker) {
        this.wsbroker = wsbroker;
    }

    public List<String> getChannels() {
        return channels;
    }

    public void setChannels(List<String> channels) {
        this.channels = channels;
    }

    public CertManagerConfig getClientTls() {
        return clientTls;
    }

    public void setClientTls(CertManagerConfig clientTls) {
        this.clientTls = clientTls;
    }

    public String getTheme() {
        return theme;
    }

    public void setTheme(String theme) {
        this.theme = theme;
    }

    public int getPosX() {
        return posX;
    }

    public void setPosX(int posX) {
        this.posX = posX;
    }

    public int getPosY() {
        return posY;
    }

    public void setPosY(int posY) {
        this.posY = posY;
    }

    public int getWidth() {
        return width;
    }

    public void setWidth(int width) {
        this.width = width;
    }

    public int getHeight() {
        return height;
    }

    public void setHeight(int height) {
        this.height = height;
    }

    public String getConfigFilePath() {
        return configFilePath;
    }

    public void setConfigFilePath(String configFilePath) {
        this.configFilePath = configFilePath;
    }
}
