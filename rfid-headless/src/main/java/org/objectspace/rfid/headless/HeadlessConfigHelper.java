package org.objectspace.rfid.headless;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.dataformat.toml.TomlMapper;
import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import org.apache.commons.configuration2.AbstractConfiguration;
import org.apache.commons.configuration2.Configuration;
import org.apache.commons.configuration2.HierarchicalConfiguration;
import org.apache.commons.configuration2.XMLConfiguration;
import org.apache.commons.configuration2.builder.FileBasedConfigurationBuilder;
import org.apache.commons.configuration2.builder.fluent.Parameters;
import org.apache.commons.configuration2.ex.ConfigurationException;
import org.objectspace.certloader.CertManager;
import org.objectspace.certloader.config.CertManagerConfig;
import org.objectspace.certloader.config.XmlConfigParser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Helper class for loading and accessing configuration for rfid-headless.
 * Supports both TOML (inventory.toml, compatible with Go cloud/certloader/v2) and legacy XML (inventory.xml).
 */
public class HeadlessConfigHelper {

	private static final Logger logger = LoggerFactory.getLogger(HeadlessConfigHelper.class);

	public static final String DEFAULT_CONFIG_FILE_TOML = "inventory.toml";
	public static final String DEFAULT_CONFIG_FILE_XML = "inventory.xml";
	public static final String DEFAULT_CONFIG_FILE = DEFAULT_CONFIG_FILE_TOML;
	public static final int DEFAULT_SLEEP_INTERVAL_MS = 300;
	public static final int DEFAULT_NUM_BLOCKS = 12;
	public static final long DEFAULT_DEBOUNCE_MILLIS = 3000L;
	public static final String DEFAULT_CLIENT_NAME = "test-java";

	/**
	 * Loads configuration from the given file path or auto-detected inventory.toml / inventory.xml.
	 */
	public static XMLConfiguration loadConfiguration(String configFilePath) throws ConfigurationException {
		String targetPath = configFilePath;
		if (targetPath == null || targetPath.trim().isEmpty()) {
			targetPath = System.getProperty("config.file", null);
		}

		File file = null;
		if (targetPath != null && !targetPath.trim().isEmpty()) {
			file = new File(targetPath);
		}

		if (file == null || !file.exists()) {
			String[] candidateNames = new String[] {
					"inventory.toml",
					"inventory.xml",
					"../inventory.toml",
					"../inventory.xml",
					"rfid-headless/inventory.toml",
					"rfid-headless/inventory.xml",
					"rfid-inventory/inventory.toml",
					"rfid-inventory/inventory.xml"
			};
			for (String candidate : candidateNames) {
				File f = new File(candidate);
				if (f.exists()) {
					file = f;
					targetPath = f.getPath();
					break;
				}
			}
		}

		if (file == null || !file.exists()) {
			logger.warn("Configuration file not found, falling back to default XML configuration builder for '{}'.", targetPath != null ? targetPath : DEFAULT_CONFIG_FILE_XML);
			targetPath = targetPath != null ? targetPath : DEFAULT_CONFIG_FILE_XML;
			file = new File(targetPath);
		} else {
			logger.info("Loading configuration from '{}'", file.getAbsolutePath());
		}

		if (file.exists() && file.getName().toLowerCase().endsWith(".toml")) {
			return loadTomlConfiguration(file);
		}

		try {
			Parameters params = new Parameters();
			FileBasedConfigurationBuilder<XMLConfiguration> builder =
					new FileBasedConfigurationBuilder<>(XMLConfiguration.class)
							.configure(params.xml().setFileName(targetPath));

			XMLConfiguration config = builder.getConfiguration();
			config.setProperty("config.file.path", file.getAbsolutePath());
			return config;
		} catch (ConfigurationException e) {
			if (file.exists()) {
				try {
					return loadTomlConfiguration(file);
				} catch (Exception tomlEx) {
					throw e;
				}
			}
			throw e;
		}
	}

	/**
	 * Loads configuration from a TOML file into an XMLConfiguration.
	 */
	public static XMLConfiguration loadTomlConfiguration(File file) throws ConfigurationException {
		try {
			TomlMapper mapper = new TomlMapper();
			JsonNode root = mapper.readTree(file);
			XMLConfiguration config = new XMLConfiguration();
			populateFromNode(config, "", root);
			config.setProperty("config.file.path", file.getAbsolutePath());
			return config;
		} catch (Exception e) {
			throw new ConfigurationException("Failed to load TOML configuration from " + file.getAbsolutePath(), e);
		}
	}

	/**
	 * Loads configuration from a TOML string into an XMLConfiguration.
	 */
	public static XMLConfiguration loadTomlConfiguration(String tomlContent) throws ConfigurationException {
		try {
			TomlMapper mapper = new TomlMapper();
			JsonNode root = mapper.readTree(tomlContent);
			XMLConfiguration config = new XMLConfiguration();
			populateFromNode(config, "", root);
			return config;
		} catch (Exception e) {
			throw new ConfigurationException("Failed to parse TOML configuration content", e);
		}
	}

	private static void populateFromNode(XMLConfiguration config, String prefix, JsonNode node) {
		if (node == null || node.isNull() || node.isMissingNode()) {
			return;
		}

		if (node.isObject()) {
			Iterator<Map.Entry<String, JsonNode>> fields = node.fields();
			while (fields.hasNext()) {
				Map.Entry<String, JsonNode> entry = fields.next();
				String field = entry.getKey();
				JsonNode child = entry.getValue();

				if ("readers".equalsIgnoreCase(field) && child.isArray()) {
					int idx = 0;
					for (JsonNode rNode : child) {
						String rPrefix = "readers.reader(" + idx + ").";
						populateReaderEntry(config, rPrefix, rNode);
						if (idx == 0) {
							populateReaderEntry(config, "readers.reader.", rNode);
							populateReaderEntry(config, "device.", rNode);
						}
						idx++;
					}
					continue;
				}

				if (("tagfeatures".equalsIgnoreCase(field) || "tags".equalsIgnoreCase(field) || "tag".equalsIgnoreCase(field))) {
					populateTagFeatures(config, child);
					continue;
				}

				if ("gui".equalsIgnoreCase(field) && child.isObject()) {
					populateFromNode(config, "gui.", child);
					if (child.has("theme")) {
						config.setProperty("inventory.theme", child.get("theme").asText());
					}
					if (child.has("ui")) {
						config.setProperty("inventory.ui", child.get("ui").asText());
					}
					if (child.has("window") && child.get("window").isObject()) {
						JsonNode win = child.get("window");
						Iterator<Map.Entry<String, JsonNode>> winFields = win.fields();
						while (winFields.hasNext()) {
							Map.Entry<String, JsonNode> wEntry = winFields.next();
							if (wEntry.getValue().isInt()) {
								config.setProperty("inventory.window." + wEntry.getKey(), wEntry.getValue().asInt());
							} else {
								config.setProperty("inventory.window." + wEntry.getKey(), wEntry.getValue().asText());
							}
						}
					}
					continue;
				}

				if ("inventory".equalsIgnoreCase(field) && child.isObject()) {
					populateFromNode(config, "inventory.", child);
					if (child.has("theme")) {
						config.setProperty("gui.theme", child.get("theme").asText());
					}
					if (child.has("window") && child.get("window").isObject()) {
						JsonNode win = child.get("window");
						Iterator<Map.Entry<String, JsonNode>> winFields = win.fields();
						while (winFields.hasNext()) {
							Map.Entry<String, JsonNode> wEntry = winFields.next();
							if (wEntry.getValue().isInt()) {
								config.setProperty("gui.window." + wEntry.getKey(), wEntry.getValue().asInt());
							} else {
								config.setProperty("gui.window." + wEntry.getKey(), wEntry.getValue().asText());
							}
						}
					}
					continue;
				}

				if ("channels".equalsIgnoreCase(field) && child.isArray()) {
					for (JsonNode ch : child) {
						if (ch != null && !ch.asText().isBlank()) {
							String chStr = ch.asText().trim();
							config.addProperty(prefix + "channels.channel", chStr);
							config.addProperty(prefix + "wsbroker.channels.channel", chStr);
							config.addProperty(prefix + "channels", chStr);
						}
					}
					continue;
				}

				if (("debounce_ms".equalsIgnoreCase(field) || "debounce".equalsIgnoreCase(field)) && prefix.isEmpty()) {
					config.setProperty("debounce", child.asLong());
					config.setProperty("debounce_ms", child.asLong());
					continue;
				}

				if (("sleep_ms".equalsIgnoreCase(field) || "sleep".equalsIgnoreCase(field)) && prefix.isEmpty()) {
					config.setProperty("sleep", child.asInt());
					config.setProperty("sleep_ms", child.asInt());
					config.setProperty("inventory.sleep", child.asInt());
					continue;
				}

				if (child.isObject()) {
					populateFromNode(config, prefix + field + ".", child);
				} else if (child.isArray()) {
					for (JsonNode arrItem : child) {
						if (arrItem.isObject()) {
							populateFromNode(config, prefix + field + ".", arrItem);
						} else {
							config.addProperty(prefix + field, arrItem.asText());
						}
					}
				} else if (child.isBoolean()) {
					config.setProperty(prefix + field, child.asBoolean());
				} else if (child.isInt()) {
					config.setProperty(prefix + field, child.asInt());
				} else if (child.isLong()) {
					config.setProperty(prefix + field, child.asLong());
				} else if (child.isDouble()) {
					config.setProperty(prefix + field, child.asDouble());
				} else {
					config.setProperty(prefix + field, child.asText());
				}
			}
		}
	}

	private static void populateReaderEntry(XMLConfiguration config, String prefix, JsonNode rNode) {
		if (rNode == null || !rNode.isObject()) {
			return;
		}
		Iterator<Map.Entry<String, JsonNode>> fields = rNode.fields();
		while (fields.hasNext()) {
			Map.Entry<String, JsonNode> entry = fields.next();
			String key = entry.getKey();
			JsonNode val = entry.getValue();

			if ("channels".equalsIgnoreCase(key) && val.isArray()) {
				for (JsonNode ch : val) {
					if (ch != null && !ch.asText().isBlank()) {
						config.addProperty(prefix + "channels.channel", ch.asText().trim());
					}
				}
				continue;
			}

			if (val.isBoolean()) {
				config.setProperty(prefix + key, val.asBoolean());
			} else if (val.isInt()) {
				config.setProperty(prefix + key, val.asInt());
			} else if (val.isLong()) {
				config.setProperty(prefix + key, val.asLong());
			} else if (val.isDouble()) {
				config.setProperty(prefix + key, val.asDouble());
			} else {
				config.setProperty(prefix + key, val.asText());
			}

			// Map aliases for FEIG compatibility
			if ("device_id".equalsIgnoreCase(key) || "id".equalsIgnoreCase(key)) {
				config.setProperty(prefix + "feig.id", val.asText());
				config.setProperty(prefix + "device.feig.id", val.asText());
			}
			if ("type".equalsIgnoreCase(key) || "device_type".equalsIgnoreCase(key)) {
				config.setProperty(prefix + "feig.type", val.asText());
				config.setProperty(prefix + "device.feig.type", val.asText());
			}
			if ("host".equalsIgnoreCase(key)) {
				config.setProperty(prefix + "feig.host", val.asText());
			}
			if ("port".equalsIgnoreCase(key)) {
				config.setProperty(prefix + "feig.port", val.asText());
			}
			if ("mode".equalsIgnoreCase(key)) {
				config.setProperty(prefix + "feig.mode", val.asText());
			}
			if ("debounce_ms".equalsIgnoreCase(key) || "debounce".equalsIgnoreCase(key)) {
				config.setProperty(prefix + "debounce", val.asLong());
			}
			if ("sleep_ms".equalsIgnoreCase(key) || "sleep".equalsIgnoreCase(key)) {
				config.setProperty(prefix + "sleep", val.asInt());
				config.setProperty(prefix + "feig.sleep", val.asInt());
			}
			if ("read_only".equalsIgnoreCase(key) || "readonly".equalsIgnoreCase(key)) {
				config.setProperty(prefix + "readonly", val.asBoolean());
			}
			if ("gate_enabled".equalsIgnoreCase(key)) {
				config.setProperty(prefix + "feig.gate.enabled", val.asBoolean());
			}
			if ("gate_poll_interval_ms".equalsIgnoreCase(key) || "gate_poll_interval".equalsIgnoreCase(key)) {
				config.setProperty(prefix + "feig.gate.pollinterval", val.asInt());
			}
			if ("buffer_poll_interval_ms".equalsIgnoreCase(key) || "buffer_poll_interval".equalsIgnoreCase(key)) {
				config.setProperty(prefix + "feig.buffer.pollinterval", val.asInt());
			}
			if ("configfile".equalsIgnoreCase(key) || "config_file".equalsIgnoreCase(key)) {
				config.setProperty(prefix + "feig.configfile", val.asText());
			}
			if ("restoreconfig".equalsIgnoreCase(key) || "restore_config".equalsIgnoreCase(key)) {
				config.setProperty(prefix + "feig.restoreconfig", val.asText());
			}
			if ("autoconfig".equalsIgnoreCase(key) || "auto_config".equalsIgnoreCase(key)) {
				config.setProperty(prefix + "feig.autoconfig", val.asBoolean());
			}
		}
	}

	private static void populateTagFeatures(XMLConfiguration config, JsonNode node) {
		if (node == null || node.isNull() || node.isMissingNode()) {
			return;
		}

		List<JsonNode> tagNodes = new ArrayList<>();
		if (node.isArray()) {
			for (JsonNode item : node) {
				if (item != null && item.isObject()) {
					if (item.has("tag") && item.get("tag").isArray()) {
						for (JsonNode sub : item.get("tag")) {
							if (sub != null && sub.isObject()) {
								tagNodes.add(sub);
							}
						}
					} else {
						tagNodes.add(item);
					}
				}
			}
		} else if (node.isObject()) {
			if (node.has("tag") && node.get("tag").isArray()) {
				for (JsonNode sub : node.get("tag")) {
					if (sub != null && sub.isObject()) {
						tagNodes.add(sub);
					}
				}
			} else if (node.has("tags") && node.get("tags").isArray()) {
				for (JsonNode sub : node.get("tags")) {
					if (sub != null && sub.isObject()) {
						tagNodes.add(sub);
					}
				}
			} else {
				tagNodes.add(node);
			}
		}

		int idx = 0;
		for (JsonNode tNode : tagNodes) {
			String name = tNode.has("name") ? tNode.get("name").asText() : "";
			int blocksize = tNode.has("blocksize") ? tNode.get("blocksize").asInt() : (tNode.has("block_size") ? tNode.get("block_size").asInt() : 4);
			int usermemory = tNode.has("usermemory") ? tNode.get("usermemory").asInt() : (tNode.has("user_memory") ? tNode.get("user_memory").asInt() : 896);
			int blocks = tNode.has("blocks") ? tNode.get("blocks").asInt() : (usermemory / (blocksize * 8));

			config.setProperty("tagfeatures.tag(" + idx + ").name", name);
			config.setProperty("tagfeatures.tag(" + idx + ").blocksize", blocksize);
			config.setProperty("tagfeatures.tag(" + idx + ").usermemory", usermemory);
			config.setProperty("tagfeatures.tag(" + idx + ").blocks", blocks);

			idx++;
		}
	}

	public static int getSleepInterval(AbstractConfiguration config) {
		if (config == null) {
			return DEFAULT_SLEEP_INTERVAL_MS;
		}
		return config.getInt("inventory.sleep", config.getInt("sleep", DEFAULT_SLEEP_INTERVAL_MS));
	}

	public static int getNumBlocks(AbstractConfiguration config) {
		if (config == null) {
			return DEFAULT_NUM_BLOCKS;
		}
		return config.getInt("numblocks", DEFAULT_NUM_BLOCKS);
	}

	public static long getDebounceMillis(AbstractConfiguration config) {
		if (config == null) {
			return DEFAULT_DEBOUNCE_MILLIS;
		}
		String[] keys = new String[] {
				"debounce",
				"inventory.debounce",
				"resend_interval",
				"resend_time",
				"tag_resend_time",
				"cooldown"
		};
		for (String key : keys) {
			if (config.containsKey(key)) {
				long val = config.getLong(key, -1L);
				if (val >= 0) {
					return val;
				}
			}
		}
		return DEFAULT_DEBOUNCE_MILLIS;
	}

	public static boolean isWsBrokerActive(AbstractConfiguration config) {
		if (config == null) {
			return false;
		}
		if (config.containsKey("wsbroker.active")) {
			return config.getBoolean("wsbroker.active", false);
		}
		if (config.containsKey("wsbroker[@active]")) {
			return config.getBoolean("wsbroker[@active]", false);
		}
		String endpoint = getWsBrokerEndpoint(config);
		return endpoint != null && !endpoint.isBlank();
	}

	public static String getClientName(AbstractConfiguration config) {
		if (config == null) {
			return DEFAULT_CLIENT_NAME;
		}
		String name = config.getString("wsbroker.name", null);
		if (name != null && !name.isBlank()) {
			return name.trim();
		}
		return config.getString("name", DEFAULT_CLIENT_NAME);
	}

	public static String getWsBrokerEndpoint(AbstractConfiguration config) {
		if (config == null) {
			return null;
		}
		String[] keys = new String[] {
				"wsbroker.url",
				"wsbroker.endpoint",
				"wsbroker.target_url",
				"wsbroker.targeturl",
				"wsbroker.uri",
				"wsbroker"
		};
		for (String key : keys) {
			String val = config.getString(key, null);
			if (val != null && !val.isBlank()) {
				return val.trim();
			}
		}
		return null;
	}

	public static List<String> getChannels(AbstractConfiguration config) {
		if (config == null) {
			return Collections.emptyList();
		}
		List<?> list = config.getList("wsbroker.channels.channel");
		if (list == null || list.isEmpty()) {
			list = config.getList("wsbroker.channels");
		}
		if (list == null || list.isEmpty()) {
			list = config.getList("channels.channel");
		}
		if (list == null || list.isEmpty()) {
			list = config.getList("channels");
		}
		if (list == null || list.isEmpty()) {
			return Collections.emptyList();
		}
		List<String> channels = new ArrayList<>();
		for (Object obj : list) {
			if (obj != null) {
				String s = obj.toString().trim();
				if (!s.isEmpty()) {
					channels.add(s);
				}
			}
		}
		return channels;
	}

	public static CertManagerConfig getClientTlsConfig(AbstractConfiguration config) {
		if (config == null) {
			return null;
		}
		String filePath = config.getString("config.file.path", null);
		if (filePath != null) {
			File f = new File(filePath);
			if (f.exists()) {
				try {
					return CertManager.loadConfigFromFile(f);
				} catch (IllegalArgumentException e) {
					logger.debug("No <clienttls> / [clienttls] block found in configuration file: {}", e.getMessage());
					return null;
				} catch (Exception e) {
					logger.warn("Failed to parse clienttls from {}: {}", filePath, e.getMessage());
					return null;
				}
			}
		}
		return null;
	}

	public static CertManagerConfig getClientTlsConfig(File file) {
		if (file == null || !file.exists()) {
			return null;
		}
		try {
			return CertManager.loadConfigFromFile(file);
		} catch (Exception e) {
			logger.warn("Failed to parse clienttls from file {}: {}", file.getAbsolutePath(), e.getMessage());
			return null;
		}
	}

	public static CertManagerConfig getClientTlsConfig(String content) {
		if (content == null || content.isBlank()) {
			return null;
		}
		try {
			if (content.trim().startsWith("<")) {
				return XmlConfigParser.parse(content);
			} else {
				return CertManager.loadConfigFromToml(content);
			}
		} catch (Exception e) {
			logger.warn("Failed to parse clienttls from content: {}", e.getMessage());
			return null;
		}
	}

	/**
	 * Extracts all configured reader instances from the <readers><reader>...</reader></readers> section.
	 * If no <readers> section exists, falls back to generating a single HeadlessReaderConfig from the <device> section.
	 */
	public static List<HeadlessReaderConfig> getReaderConfigs(AbstractConfiguration config) {
		List<HeadlessReaderConfig> readerConfigs = new ArrayList<>();
		if (config == null) {
			HeadlessReaderConfig defaultConfig = new HeadlessReaderConfig(DEFAULT_CLIENT_NAME);
			defaultConfig.setReadOnly(false);
			defaultConfig.setType("usb");
			defaultConfig.setSleepInterval(DEFAULT_SLEEP_INTERVAL_MS);
			defaultConfig.setNumBlocks(DEFAULT_NUM_BLOCKS);
			defaultConfig.setDebounceMillis(DEFAULT_DEBOUNCE_MILLIS);
			readerConfigs.add(defaultConfig);
			return readerConfigs;
		}

		if (config instanceof HierarchicalConfiguration<?> hierConfig) {
			List<?> readerNodes = hierConfig.configurationsAt("readers.reader");
			if (readerNodes != null && !readerNodes.isEmpty()) {
				int index = 1;
				for (Object nodeObj : readerNodes) {
					if (nodeObj instanceof HierarchicalConfiguration<?> node) {
						HeadlessReaderConfig rCfg = parseReaderNode(node, config, index++);
						readerConfigs.add(rCfg);
					}
				}
				if (!readerConfigs.isEmpty()) {
					return readerConfigs;
				}
			}
		}

		// Fallback: Check if indexed properties exist in standard AbstractConfiguration (e.g. BaseConfiguration in tests)
		if (config.containsKey("readers.reader(0).reader_id") || config.containsKey("readers.reader(0).id") ||
				config.containsKey("readers.reader.reader_id") || config.containsKey("readers.reader.id")) {
			int idx = 0;
			while (true) {
				String prefix = "readers.reader(" + idx + ").";
				if (!config.containsKey(prefix + "reader_id") && !config.containsKey(prefix + "id") &&
						!config.containsKey(prefix + "device.feig.id") && !config.containsKey(prefix + "feig.id") &&
						!config.containsKey(prefix + "device_id") && !config.containsKey(prefix + "readonly") &&
						!config.containsKey(prefix + "read_only")) {
					if (idx == 0) {
						// Try without index prefix
						String singlePrefix = "readers.reader.";
						if (config.containsKey(singlePrefix + "reader_id") || config.containsKey(singlePrefix + "id") ||
								config.containsKey(singlePrefix + "device.feig.id") || config.containsKey(singlePrefix + "feig.id") ||
								config.containsKey(singlePrefix + "readonly") || config.containsKey(singlePrefix + "read_only")) {
							prefix = singlePrefix;
						} else {
							break;
						}
					} else {
						break;
					}
				}

				HeadlessReaderConfig rCfg = new HeadlessReaderConfig();
				boolean enabled = config.getBoolean(prefix + "enabled",
						config.getBoolean(prefix + "active", true));
				rCfg.setEnabled(enabled);

				String readerId = config.getString(prefix + "reader_id",
						config.getString(prefix + "id",
						config.getString(prefix + "readerId",
						config.getString(prefix + "name", "reader-" + (idx + 1)))));
				rCfg.setReaderId(readerId != null && !readerId.isBlank() ? readerId.trim() : "reader-" + (idx + 1));

				boolean ro = config.getBoolean(prefix + "readonly",
						config.getBoolean(prefix + "read_only",
						config.getBoolean(prefix + "readOnly", false)));
				rCfg.setReadOnly(ro);

				String devId = config.getString(prefix + "feig.id",
						config.getString(prefix + "device.feig.id",
						config.getString(prefix + "device_id",
						config.getString(prefix + "deviceId",
						config.getString(prefix + "feig_id", null)))));
				if (devId != null && !devId.isBlank()) {
					rCfg.setDeviceId(devId.trim());
				}

				String type = config.getString(prefix + "feig.type",
						config.getString(prefix + "device.feig.type",
						config.getString(prefix + "type", "usb")));
				rCfg.setType(type != null && !type.isBlank() ? type.trim() : "usb");
				setFeigNetworkConfig(rCfg, config, prefix, config);

				String readerType = config.getString(prefix + "device.select",
						config.getString(prefix + "select",
						config.getString("device.select", "feig")));
				rCfg.setReaderType(readerType != null && !readerType.isBlank() ? readerType.trim() : "feig");

				rCfg.setSleepInterval(config.getInt(prefix + "sleep",
						config.getInt(prefix + "feig.sleep",
						config.getInt(prefix + "inventory.sleep", getSleepInterval(config)))));
				rCfg.setNumBlocks(config.getInt(prefix + "numblocks",
						config.getInt(prefix + "feig.numblocks",
						config.getInt(prefix + "device.feig.numblocks", getNumBlocks(config)))));
				rCfg.setDebounceMillis(parseDebounceFromPrefix(config, prefix, getDebounceMillis(config)));

				rCfg.setConfigFile(config.getString(prefix + "feig.configfile",
						config.getString(prefix + "device.feig.configfile",
						config.getString("device.feig.configfile", null))));
				rCfg.setRestoreConfig(config.getString(prefix + "feig.restoreconfig",
						config.getString(prefix + "device.feig.restoreconfig",
						config.getString("device.feig.restoreconfig", null))));
				rCfg.setStoreConfigFile(config.getString(prefix + "feig.storeconfigfile",
						config.getString(prefix + "device.feig.storeconfigfile",
						config.getString("device.feig.storeconfigfile", null))));
				rCfg.setHostConfigFile(config.getString(prefix + "feig.hostconfigfile",
						config.getString(prefix + "device.feig.hostconfigfile",
						config.getString("device.feig.hostconfigfile", null))));
				rCfg.setBufferedConfigFile(config.getString(prefix + "feig.bufferedconfigfile",
						config.getString(prefix + "device.feig.bufferedconfigfile",
						config.getString("device.feig.bufferedconfigfile", null))));
				rCfg.setAutoConfig(config.getBoolean(prefix + "feig.autoconfig",
						config.getBoolean(prefix + "device.feig.autoconfig",
						config.getBoolean(prefix + "autoconfig",
						config.getBoolean("device.feig.autoconfig",
						config.getBoolean("feig.autoconfig",
						config.getBoolean("autoconfig", false)))))));

				List<Object> chList = config.getList(prefix + "channels.channel");
				if (chList != null && !chList.isEmpty()) {
					List<String> channels = new ArrayList<>();
					for (Object obj : chList) {
						if (obj != null && !obj.toString().isBlank()) {
							channels.add(obj.toString().trim());
						}
					}
					rCfg.setChannels(channels);
				}

				rCfg.setRootConfiguration(config);
				readerConfigs.add(rCfg);
				idx++;
				if (prefix.equals("readers.reader.")) {
					break;
				}
			}
			if (!readerConfigs.isEmpty()) {
				return readerConfigs;
			}
		}

		// Single-Reader Legacy Fallback: Build from root <device> section
		HeadlessReaderConfig fallback = new HeadlessReaderConfig();
		fallback.setReaderId(getClientName(config));
		fallback.setEnabled(config.getBoolean("device.enabled",
				config.getBoolean("device.active",
				config.getBoolean("enabled",
				config.getBoolean("active", true)))));
		fallback.setReadOnly(config.getBoolean("device.readonly", config.getBoolean("readonly", false)));
		fallback.setDeviceId(config.getString("device.feig.id", null));
		fallback.setType(config.getString("device.feig.type", "usb"));
		fallback.setHost(config.getString("device.feig.host", null));
		fallback.setPort(config.getString("device.feig.port", null));
		fallback.setGateEnabled(config.getBoolean("device.feig.gate.enabled", false));
		setReaderModeConfig(fallback, config, "device.");
		fallback.setReaderType(config.getString("device.select", "feig"));
		fallback.setSleepInterval(getSleepInterval(config));
		fallback.setNumBlocks(getNumBlocks(config));
		fallback.setDebounceMillis(getDebounceMillis(config));
		fallback.setConfigFile(config.getString("device.feig.configfile", null));
		fallback.setRestoreConfig(config.getString("device.feig.restoreconfig", null));
		fallback.setStoreConfigFile(config.getString("device.feig.storeconfigfile", null));
		fallback.setHostConfigFile(config.getString("device.feig.hostconfigfile", null));
		fallback.setBufferedConfigFile(config.getString("device.feig.bufferedconfigfile", null));
		fallback.setAutoConfig(config.getBoolean("device.feig.autoconfig",
				config.getBoolean("feig.autoconfig",
				config.getBoolean("autoconfig", false))));
		fallback.setChannels(getChannels(config));
		fallback.setRootConfiguration(config);

		readerConfigs.add(fallback);
		return readerConfigs;
	}

	private static HeadlessReaderConfig parseReaderNode(HierarchicalConfiguration<?> node, AbstractConfiguration rootConfig, int defaultIndex) {
		HeadlessReaderConfig rCfg = new HeadlessReaderConfig();
		boolean enabled = node.getBoolean("enabled",
				node.getBoolean("active", true));
		rCfg.setEnabled(enabled);

		String readerId = node.getString("reader_id",
				node.getString("id",
				node.getString("readerId",
				node.getString("name", "reader-" + defaultIndex))));
		rCfg.setReaderId(readerId != null && !readerId.isBlank() ? readerId.trim() : "reader-" + defaultIndex);

		boolean readOnly = node.getBoolean("readonly",
				node.getBoolean("read_only",
				node.getBoolean("readOnly", false)));
		rCfg.setReadOnly(readOnly);

		String deviceId = node.getString("feig.id",
				node.getString("device.feig.id",
				node.getString("device_id",
				node.getString("deviceId",
				node.getString("feig_id", null)))));
		if (deviceId != null && !deviceId.isBlank()) {
			rCfg.setDeviceId(deviceId.trim());
		}

		String type = node.getString("feig.type",
				node.getString("device.feig.type",
				node.getString("type", "usb")));
		rCfg.setType(type != null && !type.isBlank() ? type.trim() : "usb");
		setFeigNetworkConfig(rCfg, node, "", rootConfig);

		String readerType = node.getString("device.select",
				node.getString("select",
				rootConfig.getString("device.select", "feig")));
		rCfg.setReaderType(readerType != null && !readerType.isBlank() ? readerType.trim() : "feig");

		int sleepInterval = node.getInt("sleep",
				node.getInt("feig.sleep",
				node.getInt("inventory.sleep", getSleepInterval(rootConfig))));
		rCfg.setSleepInterval(sleepInterval);

		int numBlocks = node.getInt("numblocks",
				node.getInt("feig.numblocks",
				node.getInt("device.feig.numblocks", getNumBlocks(rootConfig))));
		rCfg.setNumBlocks(numBlocks);

		rCfg.setDebounceMillis(parseDebounceFromNode(node, getDebounceMillis(rootConfig)));

		rCfg.setConfigFile(node.getString("feig.configfile",
				node.getString("device.feig.configfile",
				rootConfig.getString("device.feig.configfile", null))));
		rCfg.setRestoreConfig(node.getString("feig.restoreconfig",
				node.getString("device.feig.restoreconfig",
				rootConfig.getString("device.feig.restoreconfig", null))));
		rCfg.setStoreConfigFile(node.getString("feig.storeconfigfile",
				node.getString("device.feig.storeconfigfile",
				rootConfig.getString("device.feig.storeconfigfile", null))));
		rCfg.setHostConfigFile(node.getString("feig.hostconfigfile",
				node.getString("device.feig.hostconfigfile",
				rootConfig.getString("device.feig.hostconfigfile", null))));
		rCfg.setBufferedConfigFile(node.getString("feig.bufferedconfigfile",
				node.getString("device.feig.bufferedconfigfile",
				rootConfig.getString("device.feig.bufferedconfigfile", null))));
		rCfg.setAutoConfig(node.getBoolean("feig.autoconfig",
				node.getBoolean("device.feig.autoconfig",
				node.getBoolean("autoconfig",
				rootConfig.getBoolean("device.feig.autoconfig",
				rootConfig.getBoolean("feig.autoconfig",
				rootConfig.getBoolean("autoconfig", false)))))));

		List<Object> chList = node.getList("channels.channel");
		if (chList != null && !chList.isEmpty()) {
			List<String> channels = new ArrayList<>();
			for (Object obj : chList) {
				if (obj != null && !obj.toString().isBlank()) {
					channels.add(obj.toString().trim());
				}
			}
			rCfg.setChannels(channels);
		} else {
			rCfg.setChannels(getChannels(rootConfig));
		}

		rCfg.setRootConfiguration(rootConfig);
		return rCfg;
	}

	public static final int DEFAULT_GATE_POLL_INTERVAL_MS = 30000;

	private static void setFeigNetworkConfig(HeadlessReaderConfig reader, Configuration config,
			String prefix, AbstractConfiguration rootConfig) {
		setReaderModeConfig(reader, config, prefix);
		reader.setHost(config.getString(prefix + "feig.host",
				config.getString(prefix + "device.feig.host", rootConfig.getString("device.feig.host", null))));
		reader.setPort(config.getString(prefix + "feig.port",
				config.getString(prefix + "device.feig.port", rootConfig.getString("device.feig.port", null))));
		reader.setGateEnabled(parseGateEnabled(config, prefix, rootConfig));
	}

	private static void setReaderModeConfig(HeadlessReaderConfig reader, Configuration config, String prefix) {
		reader.setOperatingMode(config.getString(prefix + "feig.mode",
				config.getString(prefix + "device.feig.mode", "host")));
		reader.setBufferPollInterval(config.getInt(prefix + "feig.buffer.pollinterval",
				config.getInt(prefix + "feig.buffer.pollInterval",
				config.getInt(prefix + "device.feig.buffer.pollinterval",
				config.getInt(prefix + "device.feig.buffer.pollInterval", 300)))));
		reader.setGatePollInterval(parseGatePollInterval(config, prefix, DEFAULT_GATE_POLL_INTERVAL_MS));
	}

	private static boolean parseGateEnabled(Configuration config, String prefix, AbstractConfiguration rootConfig) {
		if (config.containsKey(prefix + "feig.gate.enabled")) {
			return config.getBoolean(prefix + "feig.gate.enabled", false);
		}
		if (config.containsKey(prefix + "device.feig.gate.enabled")) {
			return config.getBoolean(prefix + "device.feig.gate.enabled", false);
		}
		if (config == rootConfig) {
			return rootConfig.getBoolean("device.feig.gate.enabled", false);
		}
		return false;
	}

	private static int parseGatePollInterval(Configuration config, String prefix, int defaultVal) {
		if (config.containsKey(prefix + "feig.gate.pollinterval")) {
			int val = config.getInt(prefix + "feig.gate.pollinterval", -1);
			if (val > 0) {
				return val;
			}
		}
		if (config.containsKey(prefix + "feig.gate.pollInterval")) {
			int val = config.getInt(prefix + "feig.gate.pollInterval", -1);
			if (val > 0) {
				return val;
			}
		}
		if (config.containsKey(prefix + "device.feig.gate.pollinterval")) {
			int val = config.getInt(prefix + "device.feig.gate.pollinterval", -1);
			if (val > 0) {
				return val;
			}
		}
		if (config.containsKey(prefix + "device.feig.gate.pollInterval")) {
			int val = config.getInt(prefix + "device.feig.gate.pollInterval", -1);
			if (val > 0) {
				return val;
			}
		}
		return defaultVal;
	}

	private static long parseDebounceFromNode(HierarchicalConfiguration<?> node, long defaultVal) {
		if (node.containsKey("debounce")) {
			long val = node.getLong("debounce", -1L);
			if (val >= 0) {
				return val;
			}
		}
		if (node.containsKey("feig.debounce")) {
			long val = node.getLong("feig.debounce", -1L);
			if (val >= 0) {
				return val;
			}
		}
		if (node.containsKey("device.feig.debounce")) {
			long val = node.getLong("device.feig.debounce", -1L);
			if (val >= 0) {
				return val;
			}
		}
		if (node.containsKey("inventory.debounce")) {
			long val = node.getLong("inventory.debounce", -1L);
			if (val >= 0) {
				return val;
			}
		}
		return defaultVal;
	}

	private static long parseDebounceFromPrefix(AbstractConfiguration config, String prefix, long defaultVal) {
		if (config.containsKey(prefix + "debounce")) {
			long val = config.getLong(prefix + "debounce", -1L);
			if (val >= 0) {
				return val;
			}
		}
		if (config.containsKey(prefix + "feig.debounce")) {
			long val = config.getLong(prefix + "feig.debounce", -1L);
			if (val >= 0) {
				return val;
			}
		}
		if (config.containsKey(prefix + "device.feig.debounce")) {
			long val = config.getLong(prefix + "device.feig.debounce", -1L);
			if (val >= 0) {
				return val;
			}
		}
		if (config.containsKey(prefix + "inventory.debounce")) {
			long val = config.getLong(prefix + "inventory.debounce", -1L);
			if (val >= 0) {
				return val;
			}
		}
		return defaultVal;
	}
}
