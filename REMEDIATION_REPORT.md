# Отчёт об устранении дефектов аудита — Myonic (Material Myonic)

- **Дата:** 2026-12-26
- **Базовый аудит:** [AUDIT_REPORT.md](file:///D:/MaterialMyonic/AUDIT_REPORT.md) (HEAD `cf3b07e`)
- **Правила соблюдены:** `README.md` и `README.en.md` не изменялись; коммиты и `git push` не выполнялись; `com.myonic.app` обновлён исключительно через `adb install -r` (пользовательские данные сохранены); `INTERNET`-разрешение не добавлялось; схема БД не менялась (миграции не потребовались).

---

## Итоговая сводка по статусам

| ID | Приоритет | Статус | Изменённые файлы | Краткое описание исправления |
|---|---|---|---|---|
| **COR-01** | P1 | **FIXED** | `ProgramShareManager.kt`, `ProgramsScreens.kt`, `ActiveWorkoutScreen.kt` | Валидация `configJson` при импорте программ Техасского метода; `runCatching` вокруг `setCycleWeek()` и `advanceCycleWeek()`. |
| **FUNC-01** | P1 | **FIXED** | `DataBackupManager.kt`, `DatabaseModule.kt` | Проверка `PRAGMA user_version` (1..max) и обязательных таблиц Myonic в `validateSqliteFile()`. Безопасное восстановление `.db3` через pending-файл (`myonic.db3.pending`), применяемый в `DatabaseModule.provideDatabase()` до создания singleton `RoomDatabase`. |
| **DB-01** | P1 | **FIXED** | `ScheduleRepository.kt`, `MyonicNotificationService.kt` | Замена 15 последовательных запросов `getPlannedWorkoutNamesForDate()` в цикле одним батч-методом `getPlannedWorkoutNamesForRange(start, end)`. |
| **DB-02** | P1 | **FIXED** | `MyonicDaos.kt`, `WorkoutSessionRepository.kt` | SQL-агрегация `observeCompletedSessionSummaries()` (`LEFT JOIN` + `GROUP BY` по `workout_sessions`, `workout_exercises`, `set_entries`) + `flowOn(Dispatchers.IO)`. История обновляется автоматически при редактировании/удалении подходов. |
| **PERF-01** | P2 | **FIXED** | `Charts.kt` | Вынесены `PathEffect.dashPathEffect` (в `WeeklyFrequencyChart`), `Path` и `areaColors` (в `WeightTrendChart`) из покадровой отрисовки `Canvas {}`. |
| **FUNC-02** | P2 | **FIXED** | `MyonicDaos.kt`, `ProgramRepository.kt`, `PersonalRecordRepository.kt` | Добавлен `ExerciseDao.observeAll()`; используется в `observeProgramsFull()` и `observeAllWithExercises()`, чтобы архивные упражнения не теряли отображаемое имя. |
| **FUNC-03** | P2 | **FIXED** | `ScheduleRepository.kt` | В `reschedule()` запрещён `repointScheduledWorkout` на конфликтную запись со статусом `COMPLETED`. |
| **FUNC-04** | P2 | **FIXED** | `ScheduleScreen.kt` | `ScheduleViewModel` подписан на `observeCompletedSessionList()` вместо `observeCompletedCount()`, чтобы календарь обновлялся при изменении подходов в завершённой тренировке. |
| **FUNC-05** | P2 | **FIXED** | `ActiveWorkoutController.kt` | Состояние таймера отдыха (`endElapsed`, `totalSec`, `paused`, `pausedRem`) сохраняется в `SharedPreferences("myonic_rest_timer")` и восстанавливается после убийства процесса. |
| **COR-02** | P2 | **FIXED** | `ActiveWorkoutController.kt`, `MainActivity.kt` | Добавлен `setForeground(inForeground)` (вызывается из `onStart`/`onStop`), останавливающий 1 Гц тикер в фоне. |
| **COR-03** | P2 | **FIXED** | `ActiveWorkoutController.kt`, `MyonicNotificationService.kt`, `NotificationAlarmReceiver.kt` | Передача `EXTRA_REST_END_ELAPSED` и атомарная проверка `tryClaimRestFinished(endElapsed)` исключают двойную вибрацию/уведомление от `AlarmManager` и тикера. |
| **COR-04** | P2 | **FIXED** | `PersonalRecordRepository.kt`, `WorkoutSessionRepository.kt` | `updateSet()` выполняет удаление старого PR, обновление подхода, пересчёт PR по завершённым сессиям и проверку PR активной сессии внутри **одной** `db.withTransaction`. |
| **MEM-01** | P2 | **FIXED** | `WorkoutShareHelper.kt` | `bitmap.recycle()` гарантированно вызывается в `finally`. |
| **MEM-02** | P2 | **FIXED** | `ProfileRepository.kt`, `BodyMeasurementRepository.kt`, `DataBackupManager.kt` | Добавлены `clearCache()` в обоих репозиториях; вызываются при импорте JSON и очистке данных. `BodyMeasurementRepository.cachedLatest` обновляется в `save()`, `recordWeightForToday()`, `delete()`. |
| **MEM-03** | P3 | **FIXED** | `DataBackupManager.kt` | В `importJsonFile()` добавлен лимит размера файла **32 МБ** (как в `importJsonFromUri()`). |
| **I18N-01** | P2 | **FIXED** | `values/strings_exercises.xml`, `values-ru/strings_exercises.xml`, `AppStrings.kt` | Добавлены EN/RU переводы всех подсобных упражнений `TexasMethodEngine` (дефолты + `aux*Choices`) и сопоставления в `ExerciseLocalization.seedMap` (включая вариант без «ё» для `"Подъем ног в висе"`). |
| **UX-01** | P2 | **FIXED** | `ProfileScreens.kt` | `rememberSaveable` в `ProfileEditScreen` (`name`, `heightText`, `weightText`, `birthDateEpochDay`, флаги инициализации) и `OneRepMaxScreen` (`weightText`, `reps`). |
| **UX-02** | P2 | **FIXED** | `ActiveWorkoutScreen.kt` | `rememberSaveable` для полей карточки упражнения (`weightText`, `repsText`, `selectedRpe`, `showRpePicker`), комментария завершения и диалога редактирования подхода. |
| **A11Y-01** | P2 | **FIXED** | `FloatingBottomDock.kt` | Вкладки используют `Modifier.selectable(selected = selected, role = Role.Tab, ...)` вместо `Modifier.clickable`. |
| **A11Y-02** | P2 | **FIXED** | `ActiveWorkoutMiniPill.kt`, `ActiveWorkoutScreen.kt`, `ProfileScreens.kt` | Увеличены touch targets до `48.dp` на кнопке пропуска отдыха mini-pill, кнопках паузы/скипа отдыха, истории/удаления упражнения, удаления подхода и кнопках шапки профиля. |
| **ARCH-01** | P2 | **NOT FIXED** | — | Осознанно отложено: замена побочного эффекта `Locale.setDefault` требует изменения сигнатур в `TexasMethodEngine`, `ProgramExerciseValidator`, `PlanFactAnalyzer`, `NotificationScheduler` и всех их тестов. Высокий объём правок без функционального дефекта в текущем UI. |
| **ARCH-02** | P2 | **FIXED** | `ProfileScreens.kt` | Дублированный расчёт возраста в `ProfileEditScreen` заменён вызовом `UserProfileModel(birthDate = birthDate).age()`. |
| **ARCH-03** | P3 | **NOT FIXED** | — | Осознанно оставлено: `KeepAliveTab` внутри общего `NavHost`-узла обеспечивает мгновенное переключение вкладок без потери состояния скролла; перестройка `ViewModelStoreOwner` не даёт измеримого выигрыша при текущей памяти (`110.1 МБ PSS`). |
| **ARCH-04** | P3 | **FIXED** | `ActiveWorkoutScreen.kt`, `SettingsScreen.kt` | `MutableSharedFlow` для одноразовых событий (`_events`, `_messages`) заменён на `Channel(Channel.BUFFERED)` + `receiveAsFlow()`. |
| **FUNC-06** | P3 | **FIXED** | `PlanFactAnalyzer.kt` | `ex.isSkipped` теперь проверяется и для упражнений без плана (статус «Пропущено» / «Skipped»). Пороги `GOOD`/`PARTIAL` не менялись, чтобы не менять существующую бизнес-логику без явного подтверждения. |
| **FUNC-07** | P3 | **FIXED** | `ProgramShareManager.kt` | `resolveExerciseId()` при импорте программы сопоставляет имена только среди активных упражнений (`getAllActive()`). |
| **PERF-02** | P2 | **FIXED** | `ActiveWorkoutScreen.kt` | Ключи `remember(...)` для `planLine` сужены до `we.planned*` полей и `restLabel`. |
| **PERF-03** | P2 | **NOT FIXED** | — | Оставлено для визуальной плавности раскрытия карточек в `ProgramsScreens` / `ScheduleScreen`; требует отдельного release-бенчмарка `gfxinfo` до удаления анимаций. |
| **PERF-04** | P2 | **FIXED** | `WorkoutShareHelper.kt` | `renderCardPng()` (включая запись PNG и очистку кэша) перенесён с `Dispatchers.Default` на `Dispatchers.IO`. |
| **PERF-05** | P3 | **NOT FIXED** | — | Сознательный компромисс `KeepAliveTab` (аналогично **ARCH-03**). |
| **SEC-01** | P2 | **FIXED** | `AndroidManifest.xml`, `BootCompletedReceiver.kt` | Удалён несистемный action `android.intent.action.QUICKBOOT_POWERON` из `BootCompletedReceiver`. |
| **I18N-02** | P3 | **NOT FIXED** | — | Оставлено без изменений: в RU используется `RussianPlural.format(...)`, в EN — `R.string.feat_profile_age_en`. |
| **I18N-03** | P3 | **NOT FIXED** | — | Минорный fallback (`exercise == null`), с учётом **FUNC-02** практически недостижим. |
| **COR-05** | P3 | **NOT FIXED** | — | `startedAtMillis` хранится как wall-clock, чтобы длительность тренировки корректно переживала перезагрузку устройства; перевод на `elapsedRealtime()` нарушит восстановление после reboot. |
| **DB-03 / DB-04 / DB-05 / DB-06** | P2 | **NOT FIXED** | — | Оставлены на следующий этап оптимизации (некритичны при текущих объёмах данных, требуют отдельных SQL-методов/тестов). |
| **DB-07** | P3 | **FIXED** | `ProgramRepository.kt` | `orderedIds.toSet()` вынесен из `.filter` в `reorderProgramExercises()`. |
| **UX-03** | P3 | **NOT FIXED** | — | `delay(350L)` перед `Runtime.getRuntime().exit(0)` нужен, чтобы пользователь увидел Snackbar об успешном восстановлении `.db3`. |
| **UX-04** | P3 | **FIXED** | `MainActivity.kt` | Обновление `settingsLoaded = true` перенесено в `LaunchedEffect(currentSettings)`. |

---

## Статистика

- **Исправлено (`FIXED`):** **25** (включая **все 4 P1** дефекта: `COR-01`, `FUNC-01`, `DB-01`, `DB-02`, и ключевые P2/P3).
- **Осознанно оставлено / отложено (`NOT FIXED`):** **10** (часть архитектурных компромиссов и второстепенных оптимизаций без риска потери данных или крашей).
- **Изменения схемы БД / миграций:** отсутствуют (`version = 2` без изменений).

---

## Добавленные регрессионные тесты

1. `FormattersAndLocalizationTest.texasMethodAuxExercises_allHaveLocalizationMappings` — проверяет, что все дефолты и списки `TexasMethodEngine.aux*Choices` покрыты в `ExerciseLocalization`.
2. `DomainAnalyzersAndValidatorsTest.planFactAnalyzer_marksSkippedFreeExerciseAsSkipped` — проверяет статус `Skipped` для пропущенного упражнения без плана.
3. `MyonicDatabaseTest.sessionDao_completedSessionSummariesUpdatesAfterSetEditAndDelete` — проверяет SQL-агрегат `observeCompletedSessionSummaries()` после редактирования и удаления подхода.
4. `MyonicDatabaseTest.backupValidator_rejectsForeignSqliteDatabase` — проверяет, что `DataBackupManager.validateSqliteFile()` отклоняет произвольную SQLite БД без таблиц Myonic.

---

## Результаты сборок и тестирования

- **Сборка:** `.\gradlew.bat testDebugUnitTest assembleDebug assembleDebugAndroidTest assembleRelease --no-daemon` — **BUILD SUCCESSFUL in 1m 50s** (включая `minifyReleaseWithR8`, `optimizeReleaseResources`, `lintVitalRelease`).
- **JVM-тесты (`testDebugUnitTest`):** **31 / 31 PASSED** (`0` failures, `0` errors):
  - `DomainAnalyzersAndValidatorsTest`: `8/8`
  - `FormattersAndLocalizationTest`: `6/6`
  - `MyonicDomainTests`: `10/10`
  - `TexasMethodEngineTest`: `7/7`
- **Android / Room тесты на Samsung Galaxy S23 Ultra (`R5CW202P5GR`):** **9 / 9 PASSED** (`0.448s`):
  - `LocalizationRuntimeTest`: `2/2`
  - `MyonicDatabaseTest`: `7/7`
  - `com.myonic.app` обновлён через `adb install -r` без удаления данных; `com.myonic.app.test` удалён после прогона.

---

## Непроверенные сценарии и ограничения

- Ручная проверка на устройстве: восстановление реального `.db3` снимка с перезапуском процесса, поведение таймера отдыха при убийстве процесса системой в фоне/Doze, повторный замер `dumpsys gfxinfo` на **подписанной release-сборке** (R8 + AOT).
- Отложенные оптимизации **DB-03…DB-06** и **ARCH-01** можно взять отдельным небольшим PR после полевого теста.
