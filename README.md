# NFL Box Score

A native Android app (Kotlin, Jetpack Compose) that puts an NFL game's basic box score and its
advanced stats on one screen. There is no server, account or API key: the phone reads both sources
directly.

| Tab | What it shows | Source |
|---|---|---|
| Game | Line score, win probability, scoring plays, team stats, leaders | ESPN; win probability from rbsdm.com |
| Box Score | Every player table, with an EPA column beside the usual numbers | ESPN + rbsdm.com |
| Advanced | Quarterbacks, team offense and defense, player breakdown, situational splits, biggest plays | rbsdm.com |
| Drives | Every drive; tap for its plays with the EPA of each | rbsdm.com, or ESPN if that is missing |

Scores and stats refresh every 30 seconds while a game is on, and only while the app is on screen.
Seasons go back to 2020, where rbsdm.com's data starts. Games already opened stay readable offline.

## Data sources

- **rbsdm.com** (Ben Baldwin and Sebastian Carl, built on nflfastR) keeps one JSON file per game at
  `https://rbsdm.com/box_scores/games/<season>_<week>_<away>_<home>.json`. Tables are arrays read by
  position; `Rbsdm.kt` notes the columns.
- **ESPN**'s scoreboard and summary feeds supply the schedule, live scores and standard box score.

Neither is a documented public API, so either can change without notice. Each loads separately: if
one breaks, the other's tabs keep working. `LiveServiceTest` checks both.

Please keep the refresh rate modest and the credit on the Advanced tab. If you plan to publish the
app rather than use it yourself, ask the rbsdm.com authors first, and note that team names and logos
belong to the NFL.

## Build

Needs JDK 17+ and the Android SDK (platform 36). In Android Studio, open this folder and press Run.
From a terminal:

    ./gradlew assembleRelease        # app/build/outputs/apk/release/app-release.apk
    ./gradlew testDebugUnitTest      # parser and screen tests, offline
    LIVE_SERVICES=1 ./gradlew testDebugUnitTest --tests '*LiveServiceTest'
    ./gradlew recordRoborazziDebug   # screenshots of every screen in app/build/screens

The release build is signed with the building machine's debug key. Android refuses to update an app
signed with a different key, so uninstall first when switching between machines. The app stores no
personal data, so nothing is lost.
