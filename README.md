# BuckMe

An expense book for Android: one balance in rupees that goes down as you spend.

**[Project page](https://nodenexus.github.io/BuckMe/)**

[![BuckMe, shown in its browser demo](https://nodenexus.github.io/BuckMe/preview.png)](https://nodenexus.github.io/BuckMe/)

## What it does

- Takes an expense in seconds: what it was for, how much, and one of five categories.
- Shows today, this month or everything, with a chart per category and for the last six months.
- Warns when 80% of the monthly budget is gone.
- Asks friends for money with a UPI code that you send over WhatsApp, and works out the shares of a bill.
- Saves and loads everything as a CSV file.
- Locks with a PIN or your fingerprint, and has a light and a black theme.

## Run it

BuckMe is not in the Play Store.

1. Download `app-release.apk` from the [latest release](https://github.com/NodeNexus/BuckMe/releases/latest) on your Android phone (Android 7 or newer).
2. Open it and allow the installation from your browser.
3. Tap the card on the home screen to set your balance.

## Build it yourself

You need Android Studio with Java 17, or only the Android SDK.

```bash
git clone https://github.com/NodeNexus/BuckMe.git
cd BuckMe
./gradlew assembleDebug
```

The app is then in `app/build/outputs/apk/debug/`. A build of your own has another signature, so it cannot replace an installed release.

## Updates

The app looks for a new version twice a day at most. Before it installs one, it checks that the file is complete, that it is really BuckMe, that it is newer, and that it has the same signature. [UPDATES.md](https://github.com/NodeNexus/BuckMe/blob/main/UPDATES.md) describes how a new version is published.

## Tested

Unit tests check that a CSV file brings back exactly what was saved.

```bash
./gradlew test
```

## Good to know

- The entries are only on your phone. Save a CSV before you change phones.
- BuckMe is a notebook, not a bank. It cannot see your real account, and **Send** only lowers the balance in the app.
- It is modelled on the bank app of a video game. The savings goal, the tiers, the chapters and the sandbox come from there and use pretend money.

## Licence

No licence has been chosen for the code yet. The font Google Sans Flex comes under the [SIL Open Font License](licenses/GoogleSans-OFL.txt).
