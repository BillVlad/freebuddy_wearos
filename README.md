# FreeBuds WearOS Controller

A lightweight, native, and highly optimized WearOS application for controlling noise cancellation (ANC) and monitoring battery life on **HUAWEI FreeBuds 5i** directly from your smart watch.

This project is a standalone port inspired by the reverse-engineered Huawei Bluetooth Classic protocol.

This project is a written with AI (specially Gemini)... Ya, imma dumb for coding for Android (I will try to learn Android development, so...)

---

## 🌟 Features

- **Single-screen controls** show both earbuds, the case and all three listening modes without scrolling. If the connection drops, FreeBuddy shows a retry button.
- **Bidirectional State Sync:** Displays real-time battery status (Left, Right, Case) and actively synchronizes the ANC mode button highlight with the physical touch controls on your earbuds.
- **Samsung 2×1 card** with three one-tap actions in a scrollable group alongside other Galaxy Watch cards.
- **FreeBuddy · Заряд 2×1** displays the left earbud (L), right earbud (R) and case charge as three gauges. Tap anywhere on the card to refresh it directly from the watch.
- **Full-screen Wear OS tile** with labeled buttons. Both ANC layouts send the same Bluetooth commands in the background without opening an activity.

<img src="docs/main-screen.png" width="225" alt="Main screen mockup with charge gauges and noise cancellation selected" />

*Main screen mockup with sample readings.*

## Galaxy Watch setup

Download the APK from [GitHub Releases](https://github.com/BillVlad/freebuddy_wearos/releases/latest) and install it on the watch.

1. Pair the FreeBuds 5i with the watch, open FreeBuddy once and grant **Nearby devices** access on the watch.
2. Scroll to the bottom of a Samsung card group, tap **+** (**Добавить карточки**) and select **FreeBuddy · ANC 2×1**. The card can be placed in the same list as Samsung Health or Battery.
3. Tap the **mint** icon for noise cancellation, **blue** for awareness, or **gray** to turn both off. A white outline marks the mode reported by the earbuds on both ANC tiles. If the mode is unknown, all three buttons stay available with no outline.

<img src="app/src/main/res/drawable/compact_tile_preview.png" width="252" alt="Noise cancellation, awareness and off" />

FreeBuddy reads the mode after a tap and when Wear OS reports a new visit to the tile. The two ANC tiles share readings for five seconds. While the app is connected, it also forwards changes made on the earbuds. With the app closed, a physical switch may only appear on the next tile refresh. A reading expires after two minutes.

To add the battery card, use the same **+** menu and choose **FreeBuddy · Заряд 2×1**. The card can reuse a reading for one minute. It requests a refresh when Wear OS reports a new visit after that interval. A tap always requests a new reading. Missing values and readings older than ten minutes appear as dashes.

<img src="app/src/main/res/drawable/battery_tile_preview.png" width="252" alt="Left earbud, right earbud and charging case battery levels" />

Both compact cards, including the active mode indicator, were tested on a Galaxy Watch4 Classic (SM-R890) running One UI 8 Watch and Wear OS 6. Both cards use Samsung-specific manifest metadata (`com.samsung.android.wearable.tiles.LAYOUT_TYPE` set to `2x1`). Other launchers may ignore the size. For the standard full-screen tile, choose **FreeBuddy · Управление ANC** in the tile carousel.

### Local builds

Use `./gradlew :app:testDebugUnitTest :app:assembleRelease` for the regular package. On Windows use `gradlew.bat`. The project signs local release builds with the local Android debug key. If the installed app was signed with another key, use `./gradlew -PsideBySide :app:assembleRelease` to install a separate copy with the package ID `com.billvlad.freebuddy_wearos.tiles`. This copy needs its own Nearby devices permission.

---

## 📚 Credits & Attributions

This project wouldn't be possible without the incredible reverse-engineering and development efforts of the open-source community:

- **Original Repository & Protocol Reverse Engineering:** [TheLastGimbus/freebuddy](https://github.com/TheLastGimbus/FreeBuddy)  — the foundational project that decoded the proprietary Huawei Bluetooth Classic protocol.
- **FreeBuds 5i Reference Fork:** [wtshelyx/freebuddy_5i](https://github.com/wtshelyx/freebuddy_5i) — used as a codebase reference to adapt the protocol commands and parameters specifically for the FreeBuds 5i.

---

## 🛠️ How to Install & Run

1. Pair your **HUAWEI FreeBuds 5i** in the system Bluetooth settings of your WearOS watch.
2. Clone this repository and open it in **Android Studio**.
3. Connect your watch to your PC via **ADB over Wi-Fi** (Wireless Debugging).
4. Switch the **Build Variant** in Android Studio to `release` (the project is pre-configured to sign release builds using the auto-generated debug key for frictionless local testing with full R8 compiler optimizations).
5. Press **Run** (green triangle) to install and launch.

---

## 📝 License

This project is open-source and distributed under the Apache-2.0 license.
