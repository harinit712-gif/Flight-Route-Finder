# Flight Route & Layover Finder

A Java 17+ web application that combines connecting flight legs, computes time-zone-aware flight and layover durations, validates routes, and flags tight, long, and overnight connections. The UI follows the navy-blue dashboard style and workflow shown in the supplied project reference PDF.

## Features
- Multiple flight legs (up to 12) entered as one line per flight.
- Airport-local departure and arrival times converted using Java's IANA time-zone database (`java.time`).
- Total journey duration, time in the air, and time on the ground.
- Layover classification: **TIGHT** (under 60 minutes), **OK** (60 minutes to under 6 hours), **LONG** (6 hours or more).
- Overnight layover detection, route continuity and overlap validation.
- Clear line-numbered input errors, four built-in sample itineraries, responsive browser UI.
- JSON API: `POST /api/route`; airport list: `GET /api/airports`.
- No external libraries, database, API key, or paid service required.

## Requirements
- Java JDK 17 or later (JDK 21 recommended).
- Maven 3.8+ (optional; direct `javac` instructions are below).

## Run with Maven
From the project root:

```bash
mvn clean compile exec:java
```

Open **http://localhost:8080** in your browser.

To use another port:

**Windows PowerShell**
```powershell
$env:PORT=8081; mvn exec:java
```

**macOS / Linux**
```bash
PORT=8081 mvn exec:java
```

## Run without Maven
The app uses only the JDK. From the project root:

**Windows (PowerShell)**
```powershell
New-Item -ItemType Directory -Force out | Out-Null
javac --add-modules jdk.httpserver -d out src/main/java/com/harini/flightroute/FlightRouteFinder.java
Copy-Item -Recurse src/main/resources/* out/
java --add-modules jdk.httpserver -cp out com.harini.flightroute.FlightRouteFinder
```

**macOS / Linux**
```bash
mkdir -p out
javac --add-modules jdk.httpserver -d out src/main/java/com/harini/flightroute/FlightRouteFinder.java
cp -R src/main/resources/* out/
java --add-modules jdk.httpserver -cp out com.harini.flightroute.FlightRouteFinder
```

Then open **http://localhost:8080**.

## Entering flights
Use exactly five comma-separated fields per line:

```text
flight-number,FROM,TO,departure,arrival
```

Dates use `yyyy-MM-dd HH:mm` and times are local to the airport in that field. Example:

```text
AI101,DEL,DXB,2026-12-05 06:00,2026-12-05 08:30
AI102,DXB,LHR,2026-12-05 11:15,2026-12-05 15:40
```

Blank lines and lines beginning with `#` are ignored. The airport codes must exist in the application's airport/time-zone map. The current built-in list includes DEL, BOM, MAA, BLR, HYD, CCU, DXB, AUH, DOH, SIN, KUL, BKK, HKG, NRT, ICN, LHR, CDG, FRA, AMS, IST, JFK, EWR, LAX, SFO, ORD, YYZ, SYD, MEL, CPT and JNB.

## API

### `POST /api/route`
Send plain text (`Content-Type: text/plain`) with one flight per line. A valid request returns HTTP 200 and JSON containing legs, layovers, totals, consistency, and warnings. Invalid input returns HTTP 400:

```json
{"ok":false,"error":"Line 1: unknown airport code 'XYZ'"}
```

### `GET /api/airports`
Returns the supported airport codes, city labels, and IANA time-zone IDs.

### `GET /`
Serves the web interface. Other paths return 404. `GET /api/route` returns 405 with a `Use POST` message.

## How the calculation works
Each airport code maps to an IANA `ZoneId`. The entered local date/time is attached to that airport's zone as a `ZonedDateTime`. Durations use the underlying instants, not subtraction of local clock readings. The itinerary enforces matching connection airports and non-negative layovers. The consistency invariant is:

`total journey time = time in the air + time on the ground`

## Important scope note
This is a real-time **itinerary calculation and validation** tool: results are computed by the running Java server immediately after submission. It does not fetch airline schedules, fares, gate changes, live delays, or airport-specific minimum connection times. Users enter the flight times themselves. Live airline data would require a separate flight-data provider/API and credentials.

## Deploy as a public website (Render)
This repository includes a `Dockerfile` and `render.yaml` for deployment as a Java web service.
1. Push the project to GitHub using the steps below.
2. Sign in to [Render](https://render.com/), choose **New → Blueprint**, and connect this GitHub repository.
3. Render reads `render.yaml`, builds the Docker image and publishes the service. Use the generated `onrender.com` URL to open the live app.
4. The service uses the `PORT` environment variable supplied by the host.

The free hosting tier may sleep when idle and can take a short time to wake. Hosting providers can change free-tier terms.

## GitHub upload
1. Create a new **public** repository on GitHub, e.g. `flight-route-layover-finder`.
2. Extract this ZIP.
3. Open a terminal in the extracted project folder and run:

```bash
git init
git add .
git commit -m "Build Flight Route and Layover Finder"
git branch -M main
git remote add origin https://github.com/YOUR-USERNAME/flight-route-layover-finder.git
git push -u origin main
```

Replace `YOUR-USERNAME` with your GitHub username. Do not upload compiled output folders or personal access tokens.

## Project structure
```text
flight-route-layover-finder/
├── pom.xml
├── README.md
└── src/
    └── main/
        ├── java/com/harini/flightroute/FlightRouteFinder.java
        └── resources/public/index.html
```

## License
MIT — see `LICENSE`.
