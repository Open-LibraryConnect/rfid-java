package org.objectspace.rfid.library.inventory;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.dataformat.toml.TomlMapper;
import java.io.File;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import org.apache.commons.configuration2.XMLConfiguration;
import org.apache.commons.configuration2.builder.FileBasedConfigurationBuilder;
import org.apache.commons.configuration2.builder.fluent.Parameters;
import org.apache.commons.configuration2.ex.ConfigurationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Helper class for loading and accessing configuration for rfid-inventory.
 * Supports both modern TOML (inventory.toml) and legacy XML (inventory.xml).
 */
public class InventoryConfigHelper {

	private static final Logger logger = LoggerFactory.getLogger(InventoryConfigHelper.class);

	public static final String DEFAULT_CONFIG_FILE_TOML = "inventory.toml";
	public static final String DEFAULT_CONFIG_FILE_XML = "inventory.xml";
	public static final String DEFAULT_CONFIG_FILE = DEFAULT_CONFIG_FILE_TOML;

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
					"rfid-inventory/inventory.toml",
					"rfid-inventory/inventory.xml",
					"rfid-headless/inventory.toml",
					"rfid-headless/inventory.xml"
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
			targetPath = targetPath != null ? targetPath : DEFAULT_CONFIG_FILE;
			file = new File(targetPath);
		} else {
			logger.info("Loading inventory configuration from '{}'", file.getAbsolutePath());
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

			if ("device_id".equalsIgnoreCase(key) || "id".equalsIgnoreCase(key)) {
				config.setProperty(prefix + "feig.id", val.asText());
				config.setProperty(prefix + "device.feig.id", val.asText());
				config.setProperty("device.feig.id", val.asText());
			}
			if ("type".equalsIgnoreCase(key) || "device_type".equalsIgnoreCase(key)) {
				config.setProperty(prefix + "feig.type", val.asText());
				config.setProperty(prefix + "device.feig.type", val.asText());
				config.setProperty("device.feig.type", val.asText());
			}
			if ("select".equalsIgnoreCase(key) || "reader_type".equalsIgnoreCase(key)) {
				config.setProperty(prefix + "select", val.asText());
				config.setProperty("device.select", val.asText());
			}
			if ("host".equalsIgnoreCase(key)) {
				config.setProperty(prefix + "feig.host", val.asText());
				config.setProperty("device.feig.host", val.asText());
			}
			if ("port".equalsIgnoreCase(key)) {
				config.setProperty(prefix + "feig.port", val.asText());
				config.setProperty("device.feig.port", val.asText());
			}
			if ("mode".equalsIgnoreCase(key)) {
				config.setProperty(prefix + "feig.mode", val.asText());
				config.setProperty("device.feig.mode", val.asText());
			}
			if ("debounce_ms".equalsIgnoreCase(key) || "debounce".equalsIgnoreCase(key)) {
				config.setProperty(prefix + "debounce", val.asLong());
			}
			if ("sleep_ms".equalsIgnoreCase(key) || "sleep".equalsIgnoreCase(key)) {
				config.setProperty(prefix + "sleep", val.asInt());
				config.setProperty(prefix + "feig.sleep", val.asInt());
				config.setProperty("inventory.sleep", val.asInt());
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
}
