# WSBroker Demo (`wsbroker-demo`)

The **WSBroker Demo** (`wsbroker-demo`) module provides an interactive desktop chat GUI application (`WSChat`) demonstrating real-time WebSocket communication, mTLS certificate management via `certloader`, and channel pub/sub using `wsbrokerclient`.

---

## Features

- **Modern FlatLaf GUI**: Responsive Swing user interface with Dark and Light mode support, status KPI metric cards, and live logs.
- **Dynamic Channel Management**: Real-time pub/sub across multiple channels (`#all`, `#general`, etc.).
- **Dynamic mTLS Integration**: Dynamic certificate and token reload support using `certloader` and MiniVault.
- **NTP Time Sync Query**: Latency and clock offset probing over WebSockets.

---

## Configuration

The demo application can be configured via XML (`wschat.xml`) or TOML (`wschat.toml`). A template `wschat.xml.template` is provided:

```xml
<wschat>
    <endpoint>wss://localhost:8765/ws/demo-user/rw</endpoint>
    <client_name>demo-user</client_name>
    <subprotocols>
        <subprotocol>v1.wsbroker.ub.unibas.ch</subprotocol>
    </subprotocols>
    <tls>
        <type>DEV</type>
    </tls>
    <channels>
        <channel>all</channel>
    </channels>
</wschat>
```

---

## Launching WSChat

Run the application using the PowerShell launcher script:

```powershell
# From repository root:
.\run-wschat.ps1

# Or from wsbroker-demo submodule:
.\run-wschat.ps1
```

Or execute via Maven:

```powershell
.\mvnw.cmd -pl wsbroker-demo exec:java -Dexec.mainClass="org.objectspace.wsbrokerclient.demo.wschat.WSChat"
```
