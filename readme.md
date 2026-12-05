# Library RFID Tools

**Library RFID Tools** is a modernized Java-based multi-module software suite and hardware integration toolkit for library RFID management, ISO 15693 tag processing, FEIG electronic RFID reader control, and automated dynamic X.509 certificate management (MiniVault mTLS).

The core application of this suite is **RFID Headless** (`rfid-headless`), an autonomous background daemon that utilizes the **`rfid-core`** and **`wsbrokerclient`** libraries to interface with FEIG RFID hardware and connect directly to the **Open-LibraryConnect** WebSocket channel for real-time event streaming and remote device interaction.

The system implements the **ISO 28560-2** library RFID standard ("Finnish Data Model") and integrates with the **FEIG SDK Gen3 (v7.1.0)** for high-throughput scanning, hardware diagnostic monitoring, and firmware configuration management.

---

## License & Provenance

* **Maintainer / Copyright**: Copyright 2015-2026 info-age GmbH, Basel.
* **Original System**: Based on HAWK RFID Library Tools (Copyright 2015 Center for Information, Media and Technology (ZIMT), HAWK University of Applied Sciences and Arts Hildesheim/Holzminden/Göttingen).
* **License**: GNU General Public License v3 or later (GPLv3+).

---

## System Architecture

```mermaid
graph TD
    subgraph Hardware["RFID Reader Hardware"]
        Reader["FEIG Electronic RFID Reader<br/>(MR102 / LR1002 / PRH102)"]
        Tag["ISO 15693 Tags (NXP I-Code SLIX)"]
        Tag -->|HF 13.56 MHz| Reader
    end

    subgraph CoreLib["Hardware & Decoder Library (`rfid-core`)"]
        FeigCore["FEIG SDK Gen3 Adapter<br/>(fedm-java-api 7.1.0)"]
        FDM["FinnishDataModel<br/>(ISO 28560-2 Decoder)"]
        TSP["TagScanProcessor<br/>• Time-Based Debounce Cache"]
        WSD["WebserviceDispatcher<br/>• HMAC-SHA256 JWT Generator"]
        
        Reader --> FeigCore
        FeigCore -->|Raw Tag Blocks| TSP
        TSP -->|Raw Bytes| FDM
    end

    subgraph PKI["PKI & Zero-Downtime TLS (`certloader` / `minivaultclient`)"]
        MV["MiniVault PKI Service"]
        CM["CertManager & MiniVaultLoader<br/>• DynamicKeyManager (mTLS)<br/>• DynamicTrustManager (CA Sync)<br/>• DynamicSSLContext"]
        MV -->|Token & Cert Rotation| CM
    end

    subgraph WsClient["WebSocket Client Library (`wsbrokerclient`)"]
        WSB["WSBroker Client<br/>• Reconnect & Event Router<br/>• NTP Time Sync<br/>• Dynamic mTLS Client"]
        CM -.->|Dynamic TLS Config| WSB
    end

    subgraph CoreApp["Core Application (`rfid-headless`)"]
        Daemon["HeadlessReader Daemon Engine<br/>(Windows / Linux / Raspi aarch64)<br/>• Continuous Scan Loop<br/>• Active Tag Presence Cache<br/>• Device Metadata & Actions"]
        TSP --> Daemon
        FDM --> Daemon
        Daemon --> WSB
    end

    subgraph DesktopApp["Desktop Companion Tool (`rfid-inventory`)"]
        UI["Dual GUI (FlatLaf Swing / SWT)<br/>• KPI Cards & Live Table<br/>• Hex Tag Inspector"]
        TSP --> UI
    end

    subgraph RemoteEndpoints["Remote Infrastructure & Cloud Services"]
        OLC["Open-LibraryConnect<br/>(WSBroker WebSocket Channel)"]
        ILS["Library ILS / Webservice API"]
        MySQL["MySQL Database"]
        
        WSB <-->|Bidirectional WebSocket / mTLS| OLC
        WSD -->|HTTP POST with JWT| ILS
        Daemon -.->|Optional JDBC Export| MySQL
        UI -.->|Optional JDBC Export| MySQL
    end
```

---

## Project Modules & Repository Overview

```
Library-RFID-Tools/
├── pom.xml                                  # Root Maven multi-module POM (Java 25)
├── readme.md                                # Top-level project documentation
├── certs/                                   # Local certificates & CA store (gitignored)
├── lib/                                     # Bundled FEIG SDK Gen3 JARs & native binaries
│   ├── fedm-java-api-7.1.0.jar              # FEIG Java API (Gen3)
│   ├── fedm-funit-java-api-1.1.0.jar        # FEIG Functional Unit API
│   ├── fedm-service-java-api-11.2.1.jar     # FEIG Service API
│   ├── native/x64/                          # 64-bit Windows FEIG native driver DLLs
│   ├── native/aarch64/                      # 64-bit Linux / Raspberry Pi FEIG native driver .so
│   └── ext/                                 # Staged third-party dependency JARs
├── FEIG.ID.SDK.Gen3.Java-v7.1.0/            # Upstream FEIG Java Gen3 SDK distribution
├── FEIG.ID.SDK.Gen3.Raspi.aarch64-v7.1.0/   # FEIG Raspberry Pi aarch64 SDK distribution
├── ID_ISC.SDK.Java.Win-V5.6.3/              # Legacy FEIG SDK reference
│
├── rfid-headless/                           # [CORE APPLICATION] Continuous Headless Daemon (Open-LibraryConnect WebSocket)
├── rfid-core/                               # [LIBRARY] Shared Core Module (FEIG drivers, ISO 28560, scanning & debouncing)
├── wsbrokerclient/                          # [LIBRARY] WebSocket Client with dynamic mTLS for Open-LibraryConnect / WSBroker
├── certloader/                              # [LIBRARY] Dynamic TLS certificate loading
├── minivaultclient/                         # [LIBRARY] MiniVault PKI client
└── rfid-inventory/                          # [DESKTOP TOOL] Desktop Inventory Scanning Application (Swing/FlatLaf & SWT)
```

---

## Modules

### 1. [RFID Headless](rfid-headless/README.md) (`rfid-headless`) — **Core Application**
The primary core application of the suite: an autonomous, lightweight background daemon for Windows (x64), Linux (x64), and Raspberry Pi 4 / 5 (Linux `aarch64`):
* **Open-LibraryConnect Integration**: Connects directly to the **Open-LibraryConnect** WebSocket channel via `wsbrokerclient` for real-time bidirectional event dispatching (`rfid:tag_read`, `rfid:heartbeat`, etc.) and remote action processing.
* **Hardware & Data Processing**: Leverages `rfid-core` to discover FEIG readers, manage ISO 15693 tag reading/writing, and decode ISO 28560-2 Finnish Data Model payloads.
* **Autonomous Scanning**: Runs without GUI dependencies as a CLI tool or managed `systemd` background service with automatic hardware discovery, continuous scanning, and auto-reconnect.
* **Intelligent Caching**: Time-based debounce cache to suppress tag repeat bursts, combined with an Active Tag Presence Cache for inbound remote write routing.

### 2. [RFID Core](rfid-core/readme.md) (`rfid-core`) — **Library**
The foundational library shared across applications:
* **FEIG Reader Integration**: `FeigRFID`, `ISO15693Feig`, `ISO15693ReaderFactory` wrapping FEIG SDK Gen3 APIs.
* **Data Model**: ISO 28560 / Finnish Data Model encoding/decoding (`FinnishDataModel`, `FinnishDataModelOptionalBlock`).
* **Processing & Dispatching**: `TagScanProcessor`, `WebserviceDispatcher`, HMAC-SHA256 `JwtGenerator`, and dynamic `UrlBuilder`.

### 3. [WSBroker Client](wsbrokerclient/readme.md) (`wsbrokerclient`) — **Library**
Asynchronous WebSocket, REST, and NTP client library used to connect to the **Open-LibraryConnect** WebSocket channel and WSBroker infrastructure:
* **WebSocket Pub/Sub & Remote Actions**: Thread-safe event routing, auto-reconnect with exponential backoff, automated ping/pong heartbeats, and typed payload handling.
* **Dynamic mTLS via `certloader`**: Seamless integration with `CertLoader` for automatic client certificate rotation and CA trust updates.
* **NTP over WebSocket Time Sync**: RFC 5905 48-byte NTP synchronization over WebSocket with clock offset and round-trip latency calculations.
* **Native GUI Demo (`WSChat`)**: Complete desktop GUI client demo application with FlatLaf modern UI for channel testing and event inspection.

### 4. Certificate Loader (`certloader`) and MiniVault Client (`minivaultclient`) — **Libraries**
Automated dynamic certificate management, token lifecycle management, and zero-downtime hot-reloading for client and server certificates in Java:
* **MiniVault PKI Integration**: Automatic token renewal (`/auth/token/get`, `/auth/token/create`), certificate issuance (`/cert/create`), and CA synchronization (`/cert/ca/pem`).
* **Dynamic JSSE Components**: Custom `DynamicKeyManager`, `DynamicTrustManager`, and `DynamicSSLContext` enabling certificate rotation without JVM restarts.
* **Pluggable Backends**: MiniVault PKI, local file polling (`FILE`), environment variables (`ENV`), and in-memory self-signed generation (`DEV`).

### 5. [RFID Inventory](rfid-inventory/readme.md) (`rfid-inventory`) — **Desktop Application**
Desktop inventory scanning tool for ISO 15693 RFID tags:
* **Dual UI**: Modern Swing / FlatLaf interface with Dark/Light theme support, live search, KPI metrics cards, tag inspector, and hex dump analysis, or classic SWT native UI.
* **Data Logging**: Real-time export to SQL databases (MySQL/MariaDB) or RESTful webservices with HMAC-SHA256 JWT authorization, plus CSV export.
* **Hardware & Firmware Management**: Built-in scripts to backup and restore full EEPROM/RAM hardware parameter sets on FEIG readers (`backup-firmware.ps1`, `restore-firmware.ps1`).
* **Packaging**: Self-contained Windows runtime packaging (`jpackage`) and Inno Setup installer generator (`build-installer.ps1`).

---

## Technical Stack & Dependencies

* **Language & Runtime**: Java 25 (LTS compatibility with `--release 25`)
* **Cryptography & PKI**: BouncyCastle (bcprov 1.79, bcpkix 1.79) & Jackson (2.18.2)
* **RFID Hardware SDK**: FEIG SDK Gen3 for Java (v7.1.0) with x64 & aarch64 native driver binaries
* **UI Frameworks**:
  * [FlatLaf 3.5.4](https://www.formdev.com/flatlaf/) for modern responsive Swing GUI
  * Eclipse SWT (Standard Widget Toolkit, Windows x64) for classic interface
* **Configuration & Utilities**: Apache Commons (Configuration2 2.10.1, Collections4 4.4, Lang3 3.17.0)
* **Logging**: SLF4J 2.0.16 & Logback 1.5.12
* **Database Driver**: MySQL Connector/J 8.4.0 LTS
* **Testing**: JUnit 5 (Jupiter 5.10.2) & AssertJ (3.25.3)

---

## Prerequisites

* **Operating System**: Windows 10 / 11 (x64) or Linux (aarch64 / x86_64)
* **Java Development Kit**: JDK 25 or later (with `JAVA_HOME` environment variable configured)
* **Maven**: Apache Maven 3.9+ (optional — the included Maven Wrapper `mvnw` / `mvnw.cmd` or IDE-bundled Maven can be used directly)
* **Inno Setup 6** *(optional)*: Required only when compiling the Windows installation package (`.exe`)

---

## Building the Project

The repository provides the Maven Wrapper (`mvnw` / `mvnw.cmd`) for self-contained, reproducible builds without requiring a globally installed Maven runtime.

From the project root:

### Windows (PowerShell / CMD):
```powershell
# Compile and run test suite across all modules
.\mvnw.cmd clean test

# Build package artifacts
.\mvnw.cmd clean package
```

### Linux / macOS:
```bash
# Make wrapper executable (first time only)
chmod +x ./mvnw

# Compile and run test suite across all modules
./mvnw clean test

# Build package artifacts
./mvnw clean package
```

### Standalone Maven (if installed):
```bash
mvn clean test
mvn clean package
```

### Running Tests

Execute tests with Maven or via the standalone test runner:

```powershell
# Run the standalone TestRunner across all test suites
java -cp "rfid-inventory\target\classes;rfid-inventory\target\test-classes;lib\*;lib\ext\*" org.objectspace.rfid.TestRunner
```

---

## Quick Start: RFID Headless (Core Daemon)

### Building Distribution Packages

To build the self-contained distribution packages for Windows, Linux, and Raspberry Pi:

```powershell
# Build for all targets (Windows, Linux, Raspi):
.\build-rfid-headless-dist.ps1 -Target all

# Or build for a specific target:
.\build-rfid-headless-dist.ps1 -Target windows
.\build-rfid-headless-dist.ps1 -Target linux
.\build-rfid-headless-dist.ps1 -Target raspi
```

Output artifacts:
* `dist/rfid-headless-2.0.0-SNAPSHOT-windows-x64.zip` (Uses `FEIG.ID.SDK.Gen3.Java-v7.1.0`)
* `dist/rfid-headless-2.0.0-SNAPSHOT-linux-x64.tar.gz` and `.zip` (Uses `FEIG.ID.SDK.Gen3.Java-v7.1.0`)
* `dist/rfid-headless-2.0.0-SNAPSHOT-raspi-aarch64.tar.gz` and `.zip` (Uses `FEIG.ID.SDK.Gen3.Raspi.aarch64-v7.1.0`)

### Running RFID Headless

#### Windows:
```powershell
.\run-rfid-headless.ps1
# Or with specific options:
.\run-rfid-headless.ps1 -c inventory.xml
```

#### Linux & Raspberry Pi:
```bash
# Linux x64:
./run-rfid-headless.sh --target linux -c inventory.xml

# Raspberry Pi:
./run-rfid-headless.sh --target raspi -c inventory.xml --debounce 5000 --sleep 200
```

To install as a persistent background `systemd` service (Linux / Raspberry Pi):

```bash
sudo cp rfid-headless.service /etc/systemd/system/
sudo systemctl daemon-reload
sudo systemctl enable rfid-headless.service
sudo systemctl start rfid-headless.service
```

---

## Quick Start: RFID Inventory (Desktop)

To start the RFID Inventory application directly from the source repository:

```powershell
cd rfid-inventory
.\run-inventory.ps1
```

To build a standalone Windows setup installer:

```powershell
cd rfid-inventory
.\build-installer.ps1 -AppVersion "1.0.6"
```
