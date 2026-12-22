# PitWall

![Status: complete](https://img.shields.io/badge/status-complete-0969da?style=flat-square)

Android app for a Formula 1 prediction game with friends, backed by an ASP.NET Core API and PostgreSQL.
Friends join a private league, predict each race weekend and compare their points.
This is a solo course project at FOI, University of Zagreb.

```mermaid
flowchart LR
    App["Android app"] -->|"HTTPS, Firebase ID token"| API["PitWall API"]
    App -->|"sign-in"| Firebase["Firebase Authentication"]
    API -->|"token keys"| Firebase
    API --> DB[("PostgreSQL")]
    API -->|"calendar and results"| Jolpica["Jolpica F1 API"]
```

## Highlights

- Email and Google sign-in are 2 separate modules, and a third needs only a new folder in `android/auth/`.
- 5 scoring rules score each prediction, and each rule is its own class.
- The backend alone locks predictions at the start of main qualifying, on sprint weekends too.
- A background job fetches the results 3 hours after the race start and scores every prediction.
- A simulated clock replays the 2026 season, so the full game works after the season ends.

## Scoring

A prediction covers the main race only and counts in all leagues of the player.

| Prediction | Points |
|---|---|
| Correct pole position, taken from qualifying | 3 |
| Driver in the correct podium place | 5 per driver |
| Driver on the podium in another place | 2 per driver |
| Complete podium in the correct order | 5 extra |
| Correct fastest lap | 2 |

## Architecture

The app follows the Android guide to app architecture, and the backend has 3 layers.

| Part | Role |
|---|---|
| `android/app` | Navigation and dependency injection |
| `android/feature` | Screens and ViewModels for races, leagues and settings |
| `android/core` | Domain models, data access, shared UI |
| `android/auth` | Sign-in methods behind the `AuthProvider` interface |
| `PitWall.Api` | Endpoints, token validation, rate limits |
| `PitWall.Business` | Lock policy, scoring rules, race sync |
| `PitWall.Data` | EF Core model, migrations, Jolpica client |

## Tech stack

| Layer | Tools |
|---|---|
| Database | PostgreSQL 18, Entity Framework Core |
| Backend | ASP.NET Core on .NET 10 |
| Android app | Kotlin, Jetpack Compose, Hilt, Retrofit, DataStore, WorkManager |
| Authentication | Firebase Authentication, Credential Manager |
| Tests | xUnit, JUnit, Robolectric |
| Hosting | Google Cloud Run, Neon |

## Run locally

Requires the .NET 10 SDK, JDK 25, the Android SDK, Podman and a Firebase project with email and Google sign-in.

1. Start PostgreSQL and choose a password:
   ```bash
   podman run -d --name pitwall-db -p 127.0.0.1:5432:5432 \
     -e POSTGRES_USER=pitwall -e POSTGRES_PASSWORD=<password> docker.io/library/postgres:18
   ```
2. Save the connection string and the Firebase project ID from the `backend/` folder:
   ```bash
   dotnet user-secrets set "ConnectionStrings:PitWall" \
     "Host=localhost;Database=pitwall;Username=pitwall;Password=<password>" --project PitWall.Api
   dotnet user-secrets set "Firebase:ProjectId" "<project-id>" --project PitWall.Api
   ```
3. Start the API, which creates the tables and opens Swagger UI on `http://localhost:5000/swagger`:
   ```bash
   dotnet run --project PitWall.Api
   ```
4. Add the Android app `hr.foi.pitwall` to the Firebase project and save its `google-services.json` in `android/app/`.
5. Build the app from the `android/` folder and install it on a connected phone:
   ```bash
   ./gradlew assembleDebug
   adb install app/build/outputs/apk/debug/app-debug.apk
   ```
6. Forward the API port to the phone and open PitWall, which shows the sign-in screen:
   ```bash
   adb reverse tcp:5000 tcp:5000
   ```
7. Run the backend tests from the `backend/` folder:
   ```bash
   dotnet test --solution PitWall.sln
   ```
8. Run the Android tests from the `android/` folder, which need no phone:
   ```bash
   ./gradlew test
   ```

## Project structure

| Folder | Contents |
|---|---|
| [`android/`](android/) | Android app with its Gradle modules |
| [`backend/`](backend/) | API, business and data layers, tests, `Containerfile` |
| [`deploy/`](deploy/) | Scripts for Google Cloud Run |

## License

No license yet, so all rights are reserved.
