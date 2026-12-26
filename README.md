# Self Attendance Pro

A 100% free, ad-free, offline-first Native Android (Kotlin + XML) attendance, overtime, shift, leave, and salary tracking app (`com.selfattendance.pro`).

## Features
- **Subjects / Work Cards:** Add, search, sort (by name or time), rename, reset, delete, and view circular progress rings.
- **Interactive 7×6 Calendar:** Mark `Present`, `Absent`, `Half Day`, `OverTime (hours)`, `Shifts (M/A/N/G)`, `Holiday`, `Weekly Off`, `Leaves (PL/CL/SL/OL)`, and daily `Notes`. Swipe left/right or tap month title to navigate.
- **Summary & Detailed Breakdown:** Switch between `This month`, `All months`, and `Custom date range`, plus `More Info` detailed breakdown.
- **Salary Calculator:** Per-day wage + Half Day (`0.5×`) + Overtime hourly calculation with saved per-subject rates.
- **Free Reports (PDF & Excel `.xls`):** Generate and share formatted offline attendance reports with no paywall.
- **Free Local Backup & Restore (`.json`):** Save, share, and restore (replace or merge) attendance records anytime.
- **Quick Attendance & Search by Date:** Mark or inspect all subjects for any specific date.
- **Settings & Widget:** Daily reminder notifications, Attendance Lock toggle, and a dark Home Screen Widget.

## Tech Stack
- **Language:** Kotlin (Native Android)
- **UI:** AndroidX AppCompat, Material Components, ConstraintLayout, RecyclerView, DrawerLayout
- **Storage:** SQLite (`SQLiteOpenHelper`) + Gson JSON backup
- **Build:** Gradle 9 / AGP 9.5, `compileSdk 36`, `minSdk 26`, `targetSdk 35`

## Build
```bash
gradle assembleDebug
```
