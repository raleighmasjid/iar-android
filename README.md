# IAR for Android

The Android app for the [Islamic Association of Raleigh](https://raleighmasjid.org/). It shows prayer times, sends adhan notifications, points to the qibla and carries news from the masjid. It is written in Kotlin with Jetpack Compose and runs on Android 7.0 (API 24) and later.

There is also an [iOS app](https://github.com/raleighmasjid/iar-ios).

## Features

- **Prayer times:** adhan and iqamah times for the coming days, with the Hijri date and a countdown to the next prayer. Taraweeh appears when the schedule includes it.
- **Friday prayers:** the time, speaker and topic of each shift at the Atwater St and Page Rd campuses.
- **Prayer notifications:** can be turned on for each prayer, with a choice of two adhan recordings or silent. The sunrise notification arrives 30 minutes early.
- **Qibla:** a map that shows the direction from any point, and a live compass with haptic feedback.
- **News:** announcements that open inside the app, with a badge for unread ones.
- **Widget:** a home screen widget that counts down to the next prayer. When it is wide enough, it also lists the day's prayer times.
- **Push and in-app messages:** sent through Firebase, with links that open inside the app.
- **Donations and directions:** links to the donation site, and directions to each campus in Google Maps.

## Getting started

Git ignores the two configuration files below, and **the project doesn't build without them**.

1. Download `google-services.json` and save it as `app/google-services.json`.
   - In the [Firebase console](https://console.firebase.google.com/), open the masjid's project and go to **Project settings → General → Your apps**. Select the Android app `com.madinaapps.iarmasjid` and download the file.
   - You need access to the masjid's Firebase project. If you don't have it, ask one of the project's owners.
2. Create `secrets.properties` in the root of the project with a Google Maps API key:

   ```properties
   MAPS_API_KEY=your_key
   ```

   The key needs the Maps SDK for Android. Any value is enough to build, but the qibla map stays blank without a working key.
3. Open the project in a version of Android Studio that supports the Android Gradle plugin in [`gradle/libs.versions.toml`](gradle/libs.versions.toml), and run the `app` configuration.

### Command line

Building from the command line needs JDK 17 or later. Git also ignores `gradle-wrapper.jar`, so `./gradlew` doesn't work in a new clone. After adding the files above, create it once with an [installed copy of Gradle](https://gradle.org/install/):

```bash
gradle wrapper --gradle-version 9.9.3
```

Use the version in `gradle/wrapper/gradle-wrapper.properties`. Then build the app with:

```bash
./gradlew assembleDebug
```

### Tests

Run the unit tests:

```bash
./gradlew testDebugUnitTest
```

Run the device tests on a connected device or emulator:

```bash
./gradlew connectedDebugAndroidTest
```

The device tests change the app's notification settings, so use an emulator or a test device.

## Architecture

### Code layout

The app has one module and one activity. Compose screens observe view models, and view models get their data from repositories.

| Folder in `app/src/main/java/com/madinaapps/iarmasjid/` | Contents |
| --- | --- |
| `composable` | Compose screens, grouped by tab, and the in-app web page |
| `viewModel` | Screen state and logic |
| `data` | Repositories, saved settings and cached data |
| `api` | The API client |
| `model` | App types, with the API's types in `model/json` |
| `navigation` | Tabs, routes and opening links |
| `utils` | Notifications, alarms, link handling and small helpers |
| `widget` | The home screen widget |
| `ui/theme` | Colors and type |

Unit tests are in `app/src/test`, and device tests are in `app/src/androidTest`.

### Data and caching

The app loads data when it opens or returns to the foreground, and when the day changes while it is open. It shows cached data first, then requests new data if the cache is more than 5 minutes old.

If the prayer schedule can't be fetched, the app and widget keep using the cached one as long as it still has upcoming prayers. Cached data and settings are stored with DataStore.

Prayer times are always shown in the masjid's time zone, `America/New_York`.

### Prayer notifications

Prayer notifications are scheduled on the device with `AlarmManager` and don't depend on push.

- `NotificationController` decides which alarms to set and cancel. Each prayer on each day has its own alarm, so refreshing the schedule updates it instead of adding another.
- `AlarmReceiver` runs when an alarm goes off. It checks the current settings, posts the notification and updates the widget.
- `RefreshNotificationsWorker` refreshes the schedule and alarms about once a day, and after a restart.
- `BootReceiver` starts that refresh after a restart, because Android clears all alarms. Without a connection, the alarms are restored from the cached schedule.

The app sets alarms for up to 42 upcoming events, which covers every prayer for a week. The schedule is also updated whenever the app loads prayer times or a notification setting changes.

On Android 12, users can turn off exact alarms for the app. Notifications still arrive then, but can be late.

Each adhan sound has its own notification channel. Android doesn't let an app change a channel's sound after creating it, so **a new or replaced recording needs a new channel ID** in `NotificationType`.

### Dependencies

- [Adhan](https://github.com/batoulapps/adhan-kotlin) calculates the qibla direction. Prayer times come from the API.
- [Hilt](https://dagger.dev/hilt/) provides dependency injection.
- [Retrofit](https://github.com/square/retrofit) and [Moshi](https://github.com/square/moshi) load and parse the API's data.
- [Coil](https://github.com/coil-kt/coil) loads images.
- [Maps Compose](https://github.com/googlemaps/android-maps-compose) shows the qibla map.
- [Firebase](https://github.com/firebase/firebase-android-sdk) provides push notifications, in-app messages and analytics.

## API

The app reads two public JSON endpoints on `raleighmasjid.org`. Both are `GET` requests with no authentication or parameters. Dates are ISO 8601 with a UTC offset. Fields are required unless marked optional, and **a missing required field makes the whole response fail to load**.

### Prayer schedule

`GET https://raleighmasjid.org/API/app/prayer-schedule/`

```json
{
  "prayer_days": [
    {
      "date": "2026-12-25T00:00:00-05:00",
      "hijri": { "day": 16, "month": "Rajab", "month_numeric": 7, "year": 1448 },
      "adhan": {
        "fajr": "2026-12-25T06:07:00-05:00",
        "shuruq": "2026-12-25T07:23:00-05:00",
        "dhuhr": "2026-12-25T12:16:00-05:00",
        "asr": "2026-12-25T14:49:00-05:00",
        "maghrib": "2026-12-25T17:07:00-05:00",
        "isha": "2026-12-25T18:23:00-05:00"
      },
      "iqamah": {
        "fajr": "2026-12-25T06:30:00-05:00",
        "dhuhr": "2026-12-25T13:35:00-05:00",
        "asr": "2026-12-25T15:30:00-05:00",
        "maghrib": "2026-12-25T17:17:00-05:00",
        "isha": "2026-12-25T19:30:00-05:00",
        "taraweeh": null
      }
    }
  ],
  "friday_schedule": [
    {
      "title": "Khutbah title",
      "shift_name": "1st Shift",
      "time": "11:30",
      "campus": "atwater",
      "speaker": "Speaker name",
      "description": "About the speaker",
      "image_url": "https://raleighmasjid.org/path/to/image.jpg"
    }
  ]
}
```

- `iqamah.taraweeh` is optional.
- `time` is shown exactly as sent.
- `campus` is `atwater` or `page`. **Friday prayers at any other campus are shown under Atwater St**, so update the app before adding one to the API.

### News

`GET https://raleighmasjid.org/API/app/news/`

```json
{
  "announcements": {
    "special": null,
    "featured": null,
    "posts": [
      {
        "id": 12345,
        "title": "Post title",
        "date": "2026-12-15T11:24:52-05:00",
        "url": "https://raleighmasjid.org/post/",
        "text": "Short excerpt",
        "image": null
      }
    ]
  },
  "events": []
}
```

- `special` and `featured` are optional and have the same fields as a post. `special` is highlighted at the top of the list, and `featured` is shown first among the posts.
- `image` is optional.
- `id` is used to track which posts have been read.
- `events` must be present, although the app doesn't show it. An empty list is fine. The fields of an event are in `model/json/Event.kt`.

Both responses can include fields the app doesn't use.

### Notification links

Push notifications and in-app messages can open a page inside the app.

**Push notifications:** put the address in the message's custom data as `url`. An optional `title` sets the page title. Don't put a web address in Firebase's own link field, because Android can't open it from a notification that arrives while the app is in the background.

**In-app messages:** use the `iarmasjid` scheme for the button's action. Firebase opens normal web addresses in the browser instead.

| Link | Opens |
| --- | --- |
| `https://raleighmasjid.org/events` | That page, from a push notification |
| `iarmasjid://raleighmasjid.org/events?title=Events` | `https://raleighmasjid.org/events`, titled "Events" |

Only `https` pages on `raleighmasjid.org` and its subdomains open inside the app. Other sites, `http` links and PDFs open in the browser.

The iOS app also accepts a `link` key and `iarmasjid://open?url=…` links. This app doesn't, so use the formats above for messages that go to both.
