# Edge-LLM Smart Driver Assistant: Driver Drowsiness Detection

A hardware and software project that detects when a driver's eyes stay closed for too long. An **ESP32-S3** reads an **IR eye sensor** and warns the driver with a red LED, a buzzer and an LCD message. A **Java backend** reads every event over USB, saves it in a **SQLite** database, and a **Java dashboard** (`DrowsinessDashboard.exe`) shows the output.

## Contents

1. [What the project does](#1-what-the-project-does)
2. [System overview](#2-system-overview)
3. [Hardware](#3-hardware)
4. [Circuit diagram and wiring](#4-circuit-diagram-and-wiring)
5. [Arduino firmware](#5-arduino-firmware)
6. [Java backend](#6-java-backend)
7. [Database](#7-database)
8. [Dashboard](#8-dashboard)
9. [How to run the project](#9-how-to-run-the-project)
10. [Project structure](#10-project-structure)
11. [Troubleshooting](#11-troubleshooting)
12. [Concepts used](#12-concepts-used)
13. [Limitations and future work](#13-limitations-and-future-work)

## 1. What the project does

- Watches the driver's eye with an IR sensor (HIGH means the eye is closed, LOW means open).
- If the eye stays closed for **2 seconds**, it starts a drowsiness alert: the **red LED** turns on, the **buzzer** sounds a 2000 Hz tone, and the **LCD** shows `DROWSINESS! / Take a Rest`.
- When the eye opens again, everything returns to normal: **green LED** on, buzzer off, LCD shows `Driver Normal / Stay Alert`.
- Every change of state is sent to the laptop, stored in a database, and shown on the Java dashboard.

## 2. System overview

```
 IR eye sensor
      │ digital signal
      ▼
 ESP32-S3 (Arduino C++) ──► LCD, red LED, green LED, buzzer (via BC547)
      │
      │ USB cable, serial, 115200 baud
      ▼
 Java backend on the laptop
   SerialReader ──► AlertManager ──► DatabaseManager ──► driver_alerts.db (SQLite)
                                                              │
                                                              ▼
                                             DrowsinessDashboard.exe (Java dashboard)
```

State machine inside the ESP32:

```
            eye closed (HIGH)                 closed for 2 s
  NORMAL ───────────────────► EYE CLOSED ─────────────────────► DROWSY ALERT
     ▲                            │                                  │
     │        eye opens (LOW)     │            eye opens (LOW)       │
     └────────────────────────────┴──────────────────────────────────┘
```

A blink shorter than 2 seconds returns to NORMAL without any alert or event.

## 3. Hardware

| Part | Quantity | Purpose |
|---|---|---|
| ESP32-S3 development board | 1 | Main controller, USB serial to the laptop |
| IR sensor module (3 pins: VCC, GND, OUT) | 1 | Detects whether the eye is closed |
| 16x2 LCD with I2C backpack (address 0x27) | 1 | Shows the driver's status |
| Passive buzzer | 1 | Alarm tone (2000 Hz) |
| BC547 NPN transistor | 1 | Switches the buzzer on and off |
| Red LED and green LED | 1 each | Alert and normal indicators |
| Resistor 1 kΩ | 1 | Between GPIO 5 and the BC547 base |
| Resistor 220 Ω | 2 | One in series with each LED |
| Breadboard, jumper wires, USB cable | as needed | Connections and power |

The resistor values are typical. Use the values in your own build if they differ.

## 4. Circuit diagram and wiring

![Circuit diagram of the ESP32-S3 driver drowsiness monitor](images/circuit-diagram.svg)

A PNG copy for reports is in `images/circuit-diagram.png`.

### Pin connections

| Function | ESP32-S3 pin | Connected to |
|---|---|---|
| IR sensor output | GPIO 4 | IR module `OUT` |
| Buzzer control | GPIO 5 | 1 kΩ resistor, then BC547 base |
| Red LED | GPIO 6 | 220 Ω resistor, then red LED anode |
| Green LED | GPIO 7 | 220 Ω resistor, then green LED anode |
| I2C SDA | GPIO 8 | LCD `SDA` |
| I2C SCL | GPIO 9 | LCD `SCL` |

### Power and ground

| Part | Supply |
|---|---|
| IR sensor `VCC` | 3V3 |
| LCD `VCC` | 5V |
| Buzzer `+` | 5V |
| Every `GND` (sensor, LCD, LED cathodes, BC547 emitter) | ESP32 `GND`, all joined together |

### Buzzer driver

The buzzer needs more current than a GPIO pin should supply, so a BC547 switches it:

- GPIO 5 → 1 kΩ → BC547 **base**
- BC547 **collector** → buzzer `−`; buzzer `+` → 5V
- BC547 **emitter** → GND

The BC547 pins, flat side facing you with the legs down, are **C, B, E** from left to right.

### Wiring steps

1. Place the ESP32-S3 on the breadboard and connect the common GND rail.
2. Connect the IR sensor: `VCC` to 3V3, `GND` to GND, `OUT` to GPIO 4.
3. Connect the LCD: `GND` to GND, `VCC` to 5V, `SDA` to GPIO 8, `SCL` to GPIO 9.
4. Connect the LEDs: each LED anode through its 220 Ω resistor to GPIO 6 (red) or GPIO 7 (green), cathode to GND. The longer leg is the anode.
5. Build the buzzer driver as described above.
6. Check the wiring against the diagram, then connect the USB cable to the laptop.

## 5. Arduino firmware

File: `arduino/DriverSafety/DriverSafety.ino`

- Board: ESP32-S3. Library needed: `DIYables_LCD_I2C`. Serial speed: 115200.
- `ALERT_TIME = 2000` ms is how long the eye must stay closed before an alert.
- The loop reads the sensor every 50 ms. `normalCondition()` and `drowsinessAlert()` drive the LEDs, buzzer and LCD, and print to serial only when the state changes.
- The buzzer is driven with `ledcWriteTone`, so it plays a real 2000 Hz tone.

### Serial protocol (ESP32 to Java)

| Line sent | Meaning |
|---|---|
| `READY` | The board has started |
| `EVENT,DROWSY,<ms>` | Eyes were closed for 2 s, alert started. `<ms>` is the closed time at that moment |
| `EVENT,NORMAL,<ms>` | Driver is alert again. `<ms>` is the total time the eyes were closed in that episode (0 at power-up) |

Other lines (such as `Driver Normal`) are for the Arduino Serial Monitor and are ignored by the Java code.

## 6. Java backend

Folder: `src/main/java/` (Java 17, Maven, built in Eclipse)

| Class | Role |
|---|---|
| `SerialReader` | Opens the serial port with jSerialComm (115200, 8N1), reads each line, and turns `EVENT` lines into `SensorEvent` objects |
| `SensorEvent` | One event: a status (`NORMAL` or `DROWSY`) and a duration in milliseconds |
| `BaseManager` | Abstract class with the method `processEvent(SensorEvent)` |
| `AlertManager` | Extends `BaseManager`. Keeps every event in an `ArrayList`, the last 10 alerts in an `ArrayDeque`, and a `HashMap` of counts per status. Saves each event to the database |
| `DatabaseManager` | Creates and writes the SQLite database through JDBC, and can list all records |
| `Main` | Prints the startup banner |

Flow for each event: `SerialReader` → `AlertManager.processEvent()` → `DatabaseManager.save()`.

Console output while running:

```
ESP32 Connected Successfully!
Waiting for ESP32 data...
Received: EVENT,DROWSY,2010
DROWSINESS ALERT!
Received: EVENT,NORMAL,5230
Status: NORMAL
```

Dependencies (downloaded by Maven): `jSerialComm 2.11.0` and `sqlite-jdbc 3.50.3.0`.

## 7. Database

File: `driver_alerts.db`, created automatically in the folder where `SerialReader` runs.

Table `alerts`:

| Column | Type | Meaning |
|---|---|---|
| `id` | INTEGER, primary key, auto-increment | Event number |
| `status` | TEXT | `NORMAL` or `DROWSY` |
| `duration` | INTEGER | Milliseconds the eyes were closed |
| `event_time` | TEXT | Date and time (UTC) the event was saved |

## 8. Dashboard

`DrowsinessDashboard.exe` is the Java dashboard that presents the drowsiness alerts recorded by the backend in `driver_alerts.db`. It is not a web page hosted on GitHub: it is started on the laptop during the demo. The `dashboard/` folder is where its files go (see `dashboard/README.md`).

## 9. How to run the project

**Software needed:** Arduino IDE with the ESP32 board package and the `DIYables_LCD_I2C` library, JDK 17 or newer, and Eclipse with Maven support.

1. **Upload the firmware.** Open `arduino/DriverSafety/DriverSafety.ino`, select the ESP32-S3 board and its port, and upload. Then **close the Arduino Serial Monitor**, because only one program can use the port.
2. **Find the COM port.** Open Device Manager > Ports (COM & LPT). In `SerialReader.java`, the line `SerialPort.getCommPort("COM4")` must use your port number.
3. **Open the Java project.** In Eclipse choose File > Import > Existing Maven Projects and select this folder. Let Maven download the dependencies.
4. **Run the backend.** Right-click `SerialReader.java` > Run As > Java Application. The console shows `ESP32 Connected Successfully!`.
5. **Start the dashboard.** Double-click `DrowsinessDashboard.exe`.
6. **Test it.** Cover the IR sensor (eye closed) for more than 2 seconds. The red LED and buzzer start, the LCD shows the warning, and a `DROWSY` record is saved. Uncover it and a `NORMAL` record follows.

To run without Eclipse: `mvn clean package`, then `java -cp target/EdgeLLMDriverAssistant-1.0.0.jar SerialReader`.

## 10. Project structure

```
arduino/DriverSafety/DriverSafety.ino   ESP32-S3 firmware
src/main/java/                          Java backend (SerialReader, AlertManager, DatabaseManager, ...)
images/                                 circuit diagram (SVG and PNG)
dashboard/                              DrowsinessDashboard.exe goes here
pom.xml                                 Maven build file
Dockerfile                              container build of the Java project
```

## 11. Troubleshooting

| Problem | Fix |
|---|---|
| `Port Error!` in the console | Close the Arduino Serial Monitor and any other program using the port. Check the COM number in Device Manager and in `SerialReader.java`. |
| Connected, but no `Received:` lines | Upload the firmware from this repository again. It prints the `EVENT,...` lines the Java code waits for. |
| `Invalid duration!` | A line was cut off, usually at startup. It is safe to ignore if it does not repeat. |
| LCD is blank | Check the 5V and GND connections and the SDA/SCL wires. Adjust the contrast screw on the I2C backpack. |
| Alert never starts | Check the sensor wiring on GPIO 4 and its sensitivity screw. The sensor output must be HIGH when the eye is closed. |
| Buzzer silent | Check the BC547 pin order (C, B, E), the 1 kΩ base resistor and that the buzzer is a passive one. |
| Dashboard shows no data | Make sure `SerialReader` is running, and that the dashboard opens the same `driver_alerts.db` file that `SerialReader` writes. |

## 12. Concepts used

- **Abstraction and inheritance:** `BaseManager` is abstract; `AlertManager` extends it.
- **Polymorphism:** `AlertManager` overrides `processEvent()`.
- **Encapsulation:** `SensorEvent` keeps its fields private and exposes getters.
- **Collections:** `ArrayList` (event log), `ArrayDeque` (last 10 alerts), `HashMap` (counts by status).
- **Exception handling:** `SQLException`, `NumberFormatException` and serial errors are caught and reported.
- **JDBC:** SQLite database with a `PreparedStatement`.
- **Serial communication:** jSerialComm at 115200 baud, line-based protocol.
- **Embedded systems:** digital input, PWM tone output (`ledcWriteTone`), I2C LCD, transistor switching.

## 13. Limitations and future work

- The IR sensor detects eye closure only when it is aimed correctly at the eye; head movement and bright sunlight can affect it.
- The startup banner mentions an AI engine, which is not implemented in this version. A language model or camera-based detection could be added later.
- The alert time (2 seconds) is a constant in the firmware. It could be made adjustable.
- Possible additions: a Wi-Fi link from the ESP32, a web view of the data, and alert history charts.

## Upload this project to GitHub

Repository: https://github.com/tharanish250476/Driver-Drowsiness-Cabin-Alert-System

The repository already has an initial commit, so clone it first, copy the project files into the clone, then push:

```
git clone https://github.com/tharanish250476/Driver-Drowsiness-Cabin-Alert-System.git
cd Driver-Drowsiness-Cabin-Alert-System
# copy all project files into this folder (replace the existing README.md), then:
git add .
git commit -m "Driver drowsiness detection: ESP32-S3, Java backend, dashboard"
git push origin main
```
