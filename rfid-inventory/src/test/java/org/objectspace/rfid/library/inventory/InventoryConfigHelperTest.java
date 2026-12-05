package org.objectspace.rfid.library.inventory;

import org.apache.commons.configuration2.XMLConfiguration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.File;

import static org.junit.jupiter.api.Assertions.*;

public class InventoryConfigHelperTest {

    @Test
    @DisplayName("Test loading TOML configuration in rfid-inventory")
    public void testLoadTomlConfiguration() throws Exception {
        String toml = """
                name = "mediathek:rfidreader:01"
                wsbroker = "https://localhost:8765"
                channels = ["rfid", "all", "intern"]
                numblocks = 12
                debounce_ms = 20000
                sleep_ms = 300

                [[readers]]
                id = "reader-01"
                device_id = "52E688"
                type = "usb"
                readonly = false
                enabled = true

                [webservice]
                active = true
                client_id = "1"
                target_url = "https://inventory.sammlung.cc/inventory?clientid=1"
                http_method = "POST"
                jwt_key = "secret123"

                [database]
                active = false
                dsn = "jdbc:mysql://localhost/rfid"
                driver = "com.mysql.cj.jdbc.Driver"

                [[tagfeatures.tag]]
                name = "ISO 15693 : NXP I-Code SLIX"
                blocksize = 4
                usermemory = 896
                blocks = 32

                [[tagfeatures.tag]]
                name = "ISO15693"
                blocksize = 4
                usermemory = 896
                blocks = 32

                [inventory]
                ui = "modern"
                theme = "system"
                sleep = 300

                [inventory.window]
                posx = 100
                posy = 100
                width = 1150
                height = 700
                """;

        XMLConfiguration config = InventoryConfigHelper.loadTomlConfiguration(toml);
        assertNotNull(config);

        assertEquals("usb", config.getString("device.feig.type"));
        assertEquals("52E688", config.getString("device.feig.id"));
        assertEquals("modern", config.getString("inventory.ui"));
        assertEquals("system", config.getString("inventory.theme"));
        assertEquals(1150, config.getInt("inventory.window.width"));
        assertEquals(700, config.getInt("inventory.window.height"));

        assertEquals("ISO 15693 : NXP I-Code SLIX", config.getString("tagfeatures.tag(0).name"));
        assertEquals(4, config.getInt("tagfeatures.tag(0).blocksize"));
        assertEquals(896, config.getInt("tagfeatures.tag(0).usermemory"));
        assertEquals(32, config.getInt("tagfeatures.tag(0).blocks"));

        assertEquals("ISO15693", config.getString("tagfeatures.tag(1).name"));
        assertEquals(4, config.getInt("tagfeatures.tag(1).blocksize"));
        assertEquals(896, config.getInt("tagfeatures.tag(1).usermemory"));
        assertEquals(32, config.getInt("tagfeatures.tag(1).blocks"));

        assertTrue(config.getBoolean("webservice.active"));
        assertEquals("https://inventory.sammlung.cc/inventory?clientid=1", config.getString("webservice.target_url"));
        assertEquals("secret123", config.getString("webservice.jwt_key"));
    }

    @Test
    @DisplayName("Test loading actual inventory.toml file")
    public void testLoadActualInventoryToml() throws Exception {
        XMLConfiguration config = InventoryConfigHelper.loadConfiguration(null);
        assertNotNull(config);
        assertEquals("system", config.getString("inventory.theme"));
        assertEquals("modern", config.getString("inventory.ui"));
        assertEquals("ISO 15693 : NXP I-Code SLIX", config.getString("tagfeatures.tag(0).name"));
    }
}
