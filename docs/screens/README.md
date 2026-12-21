# Noctra on the A001

The screenshots below are native Compose captures from the isolated Android test application. The seven nights are synthetic fixtures. They do not reflect anyone’s personal sleep history. A standard install starts without records.

## Home and tracking

| Home | Midnight theme | Sleep |
|---|---|---|
| ![Home](today.png) | ![Midnight](midnight.png) | ![Sleep options](sleep.png) |

[View the active session](active.png)

## Reviewing a night

| Trends | Calendar | Morning report |
|---|---|---|
| ![Trends](insights.png) | ![Calendar](calendar.png) | ![Report](report.png) |

## Tools

| Sounds | Journal | Settings |
|---|---|---|
| ![Sound mixer](sounds.png) | ![Journal](journal.png) | ![Settings](settings.png) |

## Reproducing these views

Use the debug test packages from the project README. Use a dedicated test device. Run the entire suite to capture both the dashboard and an active session.

```powershell
adb -s SERIAL shell am instrument -w -e capture true dev.noctra.sandbox.test/dev.noctra.IsolatedRunner
adb -s SERIAL exec-out run-as dev.noctra.sandbox cat cache/ui-today.png > today.png
```

The redirect above preserves binary PNGs in PowerShell 7.4 and later. The date and time follow the device clock.
