# Комплексный технический аудит — Myonic (Material Myonic)

- **Дата аудита:** 2026-12-26
- **Ветка / HEAD:** `main` (`cf3b07e`), рабочее дерево чистое на старте аудита
- **Устройство проверки:** Samsung Galaxy S23 Ultra (`SM_S918U1` / `R5CW202P5GR`, 120 Гц)
- **Ограничения соблюдены:** `README.md` и `README.en.md` не изменялись; коммиты/push не выполнялись; `com.myonic.app` не удалялся с устройства; `INTERNET`-разрешение отсутствует; массовых правок кода в рамках аудита не вносилось.

---

## 1. Executive Summary

**Общее состояние проекта: хорошее (выше среднего для solo-инди Android-приложения), но есть ряд конкретных P1/P2-дефектов целостности данных, стабильности, производительности БД/UI и локализации, которые стоит закрыть до релиза.**

Сильные стороны, подтверждённые кодом:
- Полный офлайн-контур подтверждён и в [AndroidManifest.xml](file:///D:/MaterialMyonic/app/src/main/AndroidManifest.xml), и через `adb shell dumpsys package com.myonic.app` (`INTERNET`-разрешение отсутствует).
- Отсутствуют `GlobalScope` и `runBlocking` в `app/src/main`.
- Все `@Serializable` классы (`data.backup`, `domain.program`, `ui.navigation`) покрыты правилами в [proguard-rules.pro](file:///D:/MaterialMyonic/app/proguard-rules.pro).
- `FloatingBottomDock` корректно читает `Animatable` только внутри `offset {}` / `graphicsLayer {}` (zero recompositions при перетаскивании).
- Математические формулы в [OneRepMaxCalculator.kt](file:///D:/MaterialMyonic/app/src/main/java/com/myonic/app/domain/calculator/OneRepMaxCalculator.kt) (все 7 формул) и переход неделя 12 → пикирование в [TexasMethodEngine.kt](file:///D:/MaterialMyonic/app/src/main/java/com/myonic/app/domain/program/TexasMethodEngine.kt) (`+17.5 кг`) проверены и точны.
- Потребление памяти на реальном S23 Ultra скромное: **TOTAL PSS 110.1 МБ** (`Java Heap` 17.3 МБ, `Native Heap` 16.0 МБ, `Graphics` 52.5 МБ).

Ключевые проблемы, требующие внимания в первую очередь:
- **P1 (Краш):** Unhandled exception при переключении недели цикла с битым `configJson` (`ProgramsScreens.kt:175`).
- **P1 (Целостность данных):** Восстановление `.db3` снимка не проверяет `user_version` / схему Myonic (`DataBackupManager.kt:237-280`) и закрывает singleton `RoomDatabase` без гарантии безопасной переинициализации.
- **P1 (Производительность / N+1):** `MyonicNotificationService.syncScheduledReminders()` делает **15 последовательных проходов по БД** на каждый `MainActivity.onResume()` (`MyonicNotificationService.kt:52-57`).
- **P1 (Реактивность / Устаревшие данные):** `observeCompletedSessionList()` не подписан на `set_entries` и `workout_exercises`, выгружает все строки таблиц и маппит их без `flowOn(Dispatchers.IO)` (`WorkoutSessionRepository.kt:80-100`).
- **P2 (Локализация):** Вспомогательные упражнения `TexasMethodEngine` отсутствуют в `ExerciseLocalization.seedMap` — в EN-локали они отображаются на русском.
- **P2 (Замеры производительности на S23 Ultra):** `dumpsys gfxinfo`: 855 кадров, **5.96% janky frames** (`13.57% legacy`), `50th = 7ms`, `90th = 11ms`, `95th = 23ms`, `99th = 105ms`, `Slow UI thread = 47` при GPU `50th = 2ms` / `99th = 6ms` (см. примечание о debug-сборке).

---

## 2. Architecture

| ID | Приоритет | Достоверность | Файл | Описание |
|---|---|---|---|---|
| **ARCH-01** | P2 | Confirmed | [AppStrings.kt](file:///D:/MaterialMyonic/app/src/main/java/com/myonic/app/core/i18n/AppStrings.kt#L15), [ProgramRepository.kt](file:///D:/MaterialMyonic/app/src/main/java/com/myonic/app/data/repository/ProgramRepository.kt#L266), [MyonicNotificationService.kt](file:///D:/MaterialMyonic/app/src/main/java/com/myonic/app/core/notification/MyonicNotificationService.kt#L59) | Скрытая связь через побочный эффект `Locale.setDefault(target)`. Вызов `appStrings.localizedContext()` с отбрасыванием результата нужен только чтобы `NotificationScheduler`, `ProgramExerciseValidator`, `TexasMethodEngine` и `PlanFactAnalyzer` прочитали глобальную локаль. **Последствия:** хрупкое поведение в многопоточном окружении и при юнит-тестах. **Исправление:** передавать `Locale` / `isRussian` явным параметром или использовать строковые ресурсы на слое UI/Presenter. |
| **ARCH-02** | P2 | Confirmed | [ProfileScreens.kt](file:///D:/MaterialMyonic/app/src/main/java/com/myonic/app/ui/screens/profile/ProfileScreens.kt#L865-L877) | Дублирование расчёта возраста в `ProfileEditScreen` вместо переиспользования `UserProfileModel.age()`. |
| **ARCH-03** | P3 | Confirmed | [MyonicAppShell.kt](file:///D:/MaterialMyonic/app/src/main/java/com/myonic/app/ui/navigation/MyonicAppShell.kt#L133-L177) | Все 4 корневые вкладки живут внутри одного `composable<MyonicRoute.Schedule>` и делят один `ViewModelStoreOwner`. Это упрощает `KeepAliveTab`, но ViewModel'ы всех 4 вкладок удерживаются одновременно в памяти (включая подписки на Flow) даже после ухода на вложенный экран. |
| **ARCH-04** | P3 | Confirmed | [ActiveWorkoutScreen.kt](file:///D:/MaterialMyonic/app/src/main/java/com/myonic/app/ui/screens/workout/ActiveWorkoutScreen.kt#L272-L299), [SettingsScreen.kt](file:///D:/MaterialMyonic/app/src/main/java/com/myonic/app/ui/screens/profile/SettingsScreen.kt#L128) | `MutableSharedFlow` для одноразовых событий (`_events`, `_messages`) создан с `replay = 0, extraBufferCapacity = 0`. Если событие эмитится в момент пересоздания экрана или между сменой lifecycle-состояний, оно может потеряться. **Исправление:** `Channel(Channel.BUFFERED)` + `receiveAsFlow()`. |

---

## 3. Performance

### Фактические замеры на Samsung Galaxy S23 Ultra (120 Гц, бюджет кадра 8.33 мс)
Источник: `adb shell dumpsys gfxinfo com.myonic.app`:
- Total frames rendered: **855**
- Janky frames: **51 (5.96%)**; legacy: **116 (13.57%)**
- Frame time percentiles: **50th = 7ms**, **90th = 11ms**, **95th = 23ms**, **99th = 105ms**
- GPU percentiles: **50th = 2ms**, **90th = 3ms**, **95th = 4ms**, **99th = 6ms**
- Number Slow UI thread: **47** (против Slow issue draw commands: **11**, Slow bitmap uploads: **0**)
- Выбросы гистограммы: `200ms=3`, `250ms=2`, `350ms=1`, `400ms=1`

> Примечание: на устройстве установлена текущая сборка `com.myonic.app` (вероятно `app-debug.apk` без R8/AOT), поэтому часть задержек UI thread усиливается debug-режимом. Однако профиль явно показывает, что узкое место — **UI thread (Compose/CPU)**, а не GPU.

| ID | Приоритет | Достоверность | Файл | Описание |
|---|---|---|---|---|
| **PERF-01** | P1 | Confirmed | [Charts.kt](file:///D:/MaterialMyonic/app/src/main/java/com/myonic/app/ui/components/Charts.kt#L425-L447), [Charts.kt](file:///D:/MaterialMyonic/app/src/main/java/com/myonic/app/ui/components/Charts.kt#L253-L259) | В `WeightTrendChart` и `WeeklyFrequencyChart` объекты `Path`, `Brush.verticalGradient` и `PathEffect.dashPathEffect` аллоцируются внутри `Canvas {}` на каждом кадре пружинной анимации (120 Гц). **Исправление:** использовать `Modifier.drawWithCache {}` / кэшировать `PathEffect`. |
| **PERF-02** | P2 | Confirmed | [ActiveWorkoutScreen.kt](file:///D:/MaterialMyonic/app/src/main/java/com/myonic/app/ui/screens/workout/ActiveWorkoutScreen.kt#L795-L800) | `planLine = remember(we, restLabel)` зависит от всего объекта `we: WorkoutExerciseDetail`, поэтому пересчитывается при каждом добавлении/удалении подхода (хотя зависит только от `planned*` полей). |
| **PERF-03** | P2 | Confirmed | [ScheduleScreen.kt](file:///D:/MaterialMyonic/app/src/main/java/com/myonic/app/ui/screens/schedule/ScheduleScreen.kt#L511), [ProgramsScreens.kt](file:///D:/MaterialMyonic/app/src/main/java/com/myonic/app/ui/screens/programs/ProgramsScreens.kt#L588) | В списках программ и расписания сохраняется `animateContentSize()`, что при раскрытии/обновлении больших карточек создаёт дополнительные layout/measure проходы на 120 Гц. |
| **PERF-04** | P2 | Confirmed | [WorkoutShareHelper.kt](file:///D:/MaterialMyonic/app/src/main/java/com/myonic/app/core/share/WorkoutShareHelper.kt#L122-L124) | `renderCardPng()` запускается на `Dispatchers.Default`, но внутри выполняет блокирующий дисковый I/O (`listFiles`, `delete`, `FileOutputStream`, `bitmap.compress`). **Исправление:** вынести запись файла на `Dispatchers.IO`. |
| **PERF-05** | P3 | Confirmed | [MyonicAppShell.kt](file:///D:/MaterialMyonic/app/src/main/java/com/myonic/app/ui/navigation/MyonicAppShell.kt#L351-L382) | `KeepAliveTab` не вызывает `placeable.place()` для скрытых вкладок (хорошо), но всё равно измеряет их (`measurable.measure(constraints)`) и держит их Room-коллекторы активными при изменении данных или `bottomClearance`. |

---

## 4. Memory Management

Фактический снимок `dumpsys meminfo com.myonic.app` на S23 Ultra:
- **TOTAL PSS:** 110 136 КБ (~107.6 МБ)
- **Java Heap:** 17 344 КБ PSS (Alloc 8.4 МБ / Size 32.9 МБ)
- **Native Heap:** 15 968 КБ PSS
- **Graphics:** 52 460 КБ PSS (GL mtrack 50.5 МБ)
- **SwapPss:** 261 КБ

| ID | Приоритет | Достоверность | Файл | Описание |
|---|---|---|---|---|
| **MEM-01** | P2 | Confirmed | [WorkoutShareHelper.kt](file:///D:/MaterialMyonic/app/src/main/java/com/myonic/app/core/share/WorkoutShareHelper.kt#L146-L329) | `bitmap.recycle()` не обёрнут в `try { ... } finally { bitmap.recycle() }`. При ошибке записи PNG в кэш (~5.8 МБ для `1080×1350 ARGB_8888`) память не освобождается немедленно. |
| **MEM-02** | P2 | Confirmed | [BodyMeasurementRepository.kt](file:///D:/MaterialMyonic/app/src/main/java/com/myonic/app/data/repository/BodyMeasurementRepository.kt#L25-L27), [ProfileRepository.kt](file:///D:/MaterialMyonic/app/src/main/java/com/myonic/app/data/repository/ProfileRepository.kt#L23-L25) | In-memory кэши (`cached`, `cachedLatest`) не инвалидируются в `DataBackupManager.importJsonText()`, `clearAllUserData()` и `restoreSqliteSnapshot()`. Кроме того, `BodyMeasurementRepository.cachedLatest` не обновляется в `save()`, `recordWeightForToday()` и `delete()`, если в момент записи нет активного коллектора `observeLatest()`. |
| **MEM-03** | P3 | Confirmed | [DataBackupManager.kt](file:///D:/MaterialMyonic/app/src/main/java/com/myonic/app/data/backup/DataBackupManager.kt#L151-L154) | `importJsonFile(file)` не ограничивает размер файла (в отличие от `importJsonFromUri`, где есть лимит 32 МБ) и читает всё целиком в `String` через `readText()`. При повреждённом/огромном локальном файле возможен `OutOfMemoryError`. |

---

## 5. Database & N+1

| ID | Приоритет | Достоверность | Файл | Описание |
|---|---|---|---|---|
| **DB-01** | P1 | Confirmed | [MyonicNotificationService.kt](file:///D:/MaterialMyonic/app/src/main/java/com/myonic/app/core/notification/MyonicNotificationService.kt#L51-L57), [ScheduleRepository.kt](file:///D:/MaterialMyonic/app/src/main/java/com/myonic/app/data/repository/ScheduleRepository.kt#L245-L255), [MainActivity.kt](file:///D:/MaterialMyonic/app/src/main/java/com/myonic/app/MainActivity.kt#L165-L171) | **Шторм N+1 запросов на каждый `onResume()`:** цикл `0L..LOOKAHEAD_DAYS (14)` вызывает `getPlannedWorkoutNamesForDate(date)` 15 раз. Внутри каждого вызова запускается отдельная транзакция `ensureScheduledForRange()`, полный `getAllWorkouts()` и `getForRange()`. **Исправление:** добавить единый метод диапазона `getPlannedWorkoutNamesForRange(start, end)`. |
| **DB-02** | P1 | Confirmed | [WorkoutSessionRepository.kt](file:///D:/MaterialMyonic/app/src/main/java/com/myonic/app/data/repository/WorkoutSessionRepository.kt#L80-L100) | `observeCompletedSessionList()` подписан **только** на `workout_sessions`, при каждой эмиссии тянет **ВСЕ** `workout_exercises` и **ВСЕ** `set_entries` и выполняет `groupBy` / `flatMap` / `sumOf` **без `flowOn(Dispatchers.IO)`**. Кроме того, при редактировании или удалении подхода в завершённой тренировке список истории (тоннаж, кол-во подходов) **не обновляется**. **Исправление:** SQL-агрегация (`LEFT JOIN` + `GROUP BY`) или подписка на таблицы с `flowOn(Dispatchers.IO)`. |
| **DB-03** | P2 | Confirmed | [ScheduleRepository.kt](file:///D:/MaterialMyonic/app/src/main/java/com/myonic/app/data/repository/ScheduleRepository.kt#L171-L175) | N+1 при загрузке завершённых тренировок дня: для каждой сессии выполняются отдельные запросы `getExercisesForSession(session.id)` и `getSetsForWorkoutExercises(...)`. Можно объединить батчом по списку `sessionIds`. |
| **DB-04** | P2 | Confirmed | [WorkoutSessionRepository.kt](file:///D:/MaterialMyonic/app/src/main/java/com/myonic/app/data/repository/WorkoutSessionRepository.kt#L452-L462) | `getAnalyticsSummary(period)` всегда загружает всю историю `getCompletedSessions()`, `getAllWorkoutExercises()` и `getAllSets()`, даже если пользователь выбрал период 7 или 30 дней. |
| **DB-05** | P2 | Confirmed | [WorkoutSessionRepository.kt](file:///D:/MaterialMyonic/app/src/main/java/com/myonic/app/data/repository/WorkoutSessionRepository.kt#L105-L115) | `observeSessionFull()` подписан на всю таблицу `recordDao.observeAll()` — любое изменение любого рекорда пересчитывает открытую тренировку. А `cachedExercises` не обновляется при переименовании упражнения. |
| **DB-06** | P2 | Confirmed | [GoalSyncCoordinator.kt](file:///D:/MaterialMyonic/app/src/main/java/com/myonic/app/data/repository/GoalSyncCoordinator.kt#L34-L45) | `syncAfterRecordMutation` загружает все цели `goalDao.getAll()` и делает отдельный `getMaxWeight` запрос на каждую цель (N+1). |
| **DB-07** | P3 | Confirmed | [ProgramRepository.kt](file:///D:/MaterialMyonic/app/src/main/java/com/myonic/app/data/repository/ProgramRepository.kt#L320-L329) | В `reorderProgramExercises()` `orderedIds.toSet()` пересоздаётся внутри `.filter { ... }` на каждой итерации цикла (O(n²)). |

---

## 6. Coroutines & Flow

| ID | Приоритет | Достоверность | Файл | Описание |
|---|---|---|---|---|
| **COR-01** | P1 | Confirmed | [ProgramsScreens.kt](file:///D:/MaterialMyonic/app/src/main/java/com/myonic/app/ui/screens/programs/ProgramsScreens.kt#L175-L177), [ProgramRepository.kt](file:///D:/MaterialMyonic/app/src/main/java/com/myonic/app/data/repository/ProgramRepository.kt#L460-L468), [ProgramShareManager.kt](file:///D:/MaterialMyonic/app/src/main/java/com/myonic/app/data/backup/ProgramShareManager.kt#L220-L231) | **Необработанный краш (Unhandled Exception):** `ProgramsViewModel.setCycleWeek()` вызывает `programRepo.setCycleWeek()` без `runCatching`. `ProgramShareManager` сохраняет `configJson` без валидации. При переключении недели на импортированной программе с битым `configJson` выбрасывается `IllegalStateException` и приложение падает. |
| **COR-02** | P2 | Confirmed | [ActiveWorkoutController.kt](file:///D:/MaterialMyonic/app/src/main/java/com/myonic/app/ui/state/ActiveWorkoutController.kt#L154-L169) | `tickerJob` продолжает тикать **раз в секунду даже в фоне**, пока есть активная сессия, постоянно обновляя `_bannerState`. **Исправление:** останавливать тикер при уходе приложения в фон (`ProcessLifecycleOwner`) и пересчитывать в `syncOnResume()`. |
| **COR-03** | P2 | Confirmed | [ActiveWorkoutController.kt](file:///D:/MaterialMyonic/app/src/main/java/com/myonic/app/ui/state/ActiveWorkoutController.kt#L175-L180), [NotificationAlarmReceiver.kt](file:///D:/MaterialMyonic/app/src/main/java/com/myonic/app/core/notification/NotificationAlarmReceiver.kt#L43-L47) | Возможная гонка между `AlarmManager` (`NotificationAlarmReceiver`) и `delay(1000L)` в `ActiveWorkoutController.tick()`: если alarm сработает на миллисекунды раньше `tick()`, оба пути вызовут `haptics.timerDone()` и `showRestFinishedNotification()`. |
| **COR-04** | P2 | Confirmed | [WorkoutSessionRepository.kt](file:///D:/MaterialMyonic/app/src/main/java/com/myonic/app/data/repository/WorkoutSessionRepository.kt#L324-L352) | `updateSet()` разделён на 3 отдельные транзакции (`updateSet`, `recalculateAfterDeletion`, `checkAndRecordForSet`). При быстром редактировании двух подходов одного упражнения возможна гонка состояний при расчёте PR. |
| **COR-05** | P3 | Confirmed | [ActiveWorkoutController.kt](file:///D:/MaterialMyonic/app/src/main/java/com/myonic/app/ui/state/ActiveWorkoutController.kt#L194) | Таймер длительности тренировки считает от `System.currentTimeMillis()` (wall-clock), поэтому при изменении системного времени/NTP во время тренировки значение может прыгнуть (в отличие от таймера отдыха на `elapsedRealtime()`). |

---

## 7. Functional Bugs

| ID | Приоритет | Достоверность | Файл | Описание |
|---|---|---|---|---|
| **FUNC-01** | P1 | Confirmed | [DataBackupManager.kt](file:///D:/MaterialMyonic/app/src/main/java/com/myonic/app/data/backup/DataBackupManager.kt#L237-L280) | `verifySqliteBackup()` проверяет только заголовок SQLite и `PRAGMA integrity_check`, но **не проверяет `PRAGMA user_version` и наличие таблиц Myonic**. Кроме того, `restoreSqliteSnapshot()` вызывает `db.close()` на singleton `MyonicDatabase`, после чего активные `Flow` / `InvalidationTracker` могут оказаться в неконсистентном состоянии. |
| **FUNC-02** | P2 | Confirmed | [ProgramRepository.kt](file:///D:/MaterialMyonic/app/src/main/java/com/myonic/app/data/repository/ProgramRepository.kt#L52), [PersonalRecordRepository.kt](file:///D:/MaterialMyonic/app/src/main/java/com/myonic/app/data/repository/PersonalRecordRepository.kt#L28) | `observeProgramsFull()` и `observeAllWithExercises()` используют `exerciseDao.observeActive()` вместо всех упражнений. Если упражнение **архивировано**, в программах и рекордах вместо его реального имени отобразится заглушка «Упражнение» / «Exercise». |
| **FUNC-03** | P2 | Confirmed | [ScheduleRepository.kt](file:///D:/MaterialMyonic/app/src/main/java/com/myonic/app/data/repository/ScheduleRepository.kt#L262-L273) | В `reschedule()`, если целевой день уже содержит запись с тем же `programWorkoutId` и статусом `COMPLETED`, `sessionDao.repointScheduledWorkout(current.id, conflict.id)` переназначит сессию с переносимой тренировки на уже завершённую. |
| **FUNC-04** | P2 | Confirmed | [ScheduleScreen.kt](file:///D:/MaterialMyonic/app/src/main/java/com/myonic/app/ui/screens/schedule/ScheduleScreen.kt#L155-L163) | `ScheduleViewModel` подписывается на `observeProgramsFull()` и `observeCompletedCount()`, но не обновляется при редактировании/удалении подхода в уже завершённой тренировке. |
| **FUNC-05** | P2 | Confirmed | [ActiveWorkoutController.kt](file:///D:/MaterialMyonic/app/src/main/java/com/myonic/app/ui/state/ActiveWorkoutController.kt#L45-L52) | После убийства процесса (process death) `restEndElapsedRealtime` и `_restTimer` сбрасываются, но `AlarmManager` alarm остаётся запланированным — уведомление придёт, хотя UI таймер не показывает. |
| **FUNC-06** | P3 | Confirmed | [PlanFactAnalyzer.kt](file:///D:/MaterialMyonic/app/src/main/java/com/myonic/app/domain/analysis/PlanFactAnalyzer.kt#L52-L57), [PlanFactAnalyzer.kt](file:///D:/MaterialMyonic/app/src/main/java/com/myonic/app/domain/analysis/PlanFactAnalyzer.kt#L80-L84) | (1) `ex.isSkipped` не проверяется для упражнений без плана (показывает «Не выполнено» вместо «Пропущено»); (2) пороги `GOOD`/`PARTIAL` отличаются между упражнением (`80/50%`) и тренировкой (`85/60%`). |
| **FUNC-07** | P3 | Confirmed | [ProgramShareManager.kt](file:///D:/MaterialMyonic/app/src/main/java/com/myonic/app/data/backup/ProgramShareManager.kt#L174-L177) | При импорте программы `resolveExerciseId` сопоставляет имя среди **всех** упражнений, включая архивные, и может привязать программу к архивному упражнению. |

---

## 8. UI/UX

| ID | Приоритет | Достоверность | Файл | Описание |
|---|---|---|---|---|
| **UX-01** | P2 | Confirmed | [ProfileScreens.kt](file:///D:/MaterialMyonic/app/src/main/java/com/myonic/app/ui/screens/profile/ProfileScreens.kt#L837-L844), [ProfileScreens.kt](file:///D:/MaterialMyonic/app/src/main/java/com/myonic/app/ui/screens/profile/ProfileScreens.kt#L1254-L1255) | В `ProfileEditScreen` (`name`, `heightText`, `weightText`, `birthDate`) и `OneRepMaxScreen` (`weightText`, `reps`) используется `remember` вместо `rememberSaveable` — при повороте экрана введённые данные теряются. |
| **UX-02** | P2 | Confirmed | [ActiveWorkoutScreen.kt](file:///D:/MaterialMyonic/app/src/main/java/com/myonic/app/ui/screens/workout/ActiveWorkoutScreen.kt#L447), [ActiveWorkoutScreen.kt](file:///D:/MaterialMyonic/app/src/main/java/com/myonic/app/ui/screens/workout/ActiveWorkoutScreen.kt#L482-L485), [ActiveWorkoutScreen.kt](file:///D:/MaterialMyonic/app/src/main/java/com/myonic/app/ui/screens/workout/ActiveWorkoutScreen.kt#L777-L779) | Поля ввода в карточке упражнения (`weightText`, `repsText`, `selectedRpe`), в диалоге редактирования подхода и в диалоге завершения тренировки (`comment`) используют `remember` вместо `rememberSaveable`. |
| **UX-03** | P3 | Confirmed | [SettingsScreen.kt](file:///D:/MaterialMyonic/app/src/main/java/com/myonic/app/ui/screens/profile/SettingsScreen.kt#L217) | Искусственная задержка `kotlinx.coroutines.delay(350L)` перед перезапуском приложения после восстановления `.db3` снимка (работает как UX-пауза для показа Snackbar, но может ощущаться как подвисание). |
| **UX-04** | P3 | Confirmed | [MainActivity.kt](file:///D:/MaterialMyonic/app/src/main/java/com/myonic/app/MainActivity.kt#L80-L82) | Побочный эффект внутри композиции (`settingsLoaded = true` в теле `setContent`). |

---

## 9. Accessibility

| ID | Приоритет | Достоверность | Файл | Описание |
|---|---|---|---|---|
| **A11Y-01** | P2 | Confirmed | [FloatingBottomDock.kt](file:///D:/MaterialMyonic/app/src/main/java/com/myonic/app/ui/navigation/FloatingBottomDock.kt#L241-L255) | Элементы вкладок используют `Modifier.clickable(...)` без `Role.Tab` и семантики `selected` (`Modifier.selectable`). TalkBack не объявляет выбранную вкладку. |
| **A11Y-02** | P2 | Confirmed | [ActiveWorkoutScreen.kt](file:///D:/MaterialMyonic/app/src/main/java/com/myonic/app/ui/screens/workout/ActiveWorkoutScreen.kt#L735-L744), [ActiveWorkoutScreen.kt](file:///D:/MaterialMyonic/app/src/main/java/com/myonic/app/ui/screens/workout/ActiveWorkoutScreen.kt#L833-L843), [ActiveWorkoutScreen.kt](file:///D:/MaterialMyonic/app/src/main/java/com/myonic/app/ui/screens/workout/ActiveWorkoutScreen.kt#L899), [ActiveWorkoutMiniPill.kt](file:///D:/MaterialMyonic/app/src/main/java/com/myonic/app/ui/navigation/ActiveWorkoutMiniPill.kt#L141-L148), [ProfileScreens.kt](file:///D:/MaterialMyonic/app/src/main/java/com/myonic/app/ui/screens/profile/ProfileScreens.kt#L305) | Интерактивные кнопки меньше минимальных `48.dp` (Material Accessibility): удаление подхода `32.dp`, пропуск отдыха на mini-pill `36.dp`, пауза/скип отдыха `38.dp`, история/удаление упражнения `40.dp`, кнопки шапки профиля `42.dp`. |

---

## 10. Localization

| ID | Приоритет | Достоверность | Файл | Описание |
|---|---|---|---|---|
| **I18N-01** | P2 | Confirmed | [TexasMethodEngine.kt](file:///D:/MaterialMyonic/app/src/main/java/com/myonic/app/domain/program/TexasMethodEngine.kt#L82-L86), [TexasMethodEngine.kt](file:///D:/MaterialMyonic/app/src/main/java/com/myonic/app/domain/program/TexasMethodEngine.kt#L137-L166), [AppStrings.kt](file:///D:/MaterialMyonic/app/src/main/java/com/myonic/app/core/i18n/AppStrings.kt#L34-L83) | Большинство подсобных упражнений Техасского метода (включая дефолтные `"Растянутый суперсет: бицепс+трицепс"`, `"Тяга верхнего блока узким/широким хватом"`, `"Молитва в блоке"`, а также `"Становая тяга с плинтов (ниже колена)"`, `"Тяга трэп-грифа"`, `"Обратная гиперэкстензия"`, `"Тяга пендли"`, `"Копенгагенская планка"`, `"Скручивания на фитболе"` и др.) **отсутствуют в `ExerciseLocalization.seedMap`**. В английской локали они отображаются на русском. |
| **I18N-02** | P3 | Confirmed | [ProfileScreens.kt](file:///D:/MaterialMyonic/app/src/main/java/com/myonic/app/ui/screens/profile/ProfileScreens.kt#L258), [ProfileScreens.kt](file:///D:/MaterialMyonic/app/src/main/java/com/myonic/app/ui/screens/profile/ProfileScreens.kt#L881) | Хардкодные русские формы множественного числа `"год", "года", "лет"` непосредственно в UI-файле вместо `plurals` или строковых ресурсов. |
| **I18N-03** | P3 | Confirmed | [Mappers.kt](file:///D:/MaterialMyonic/app/src/main/java/com/myonic/app/data/repository/Mappers.kt#L67), [Mappers.kt](file:///D:/MaterialMyonic/app/src/main/java/com/myonic/app/data/repository/Mappers.kt#L114) | Fallback-строки `"Упражнение"` / `"Exercise"` вычисляются в момент маппинга через `LocaleHelper.isRussian()` и не обновляются при переключении языка без переэмита Flow БД. |

---

## 11. Security & Privacy

- `INTERNET`-разрешение отсутствует (подтверждено в `AndroidManifest.xml` и `dumpsys package`).
- `allowBackup="false"` и `data_extraction_rules.xml` исключают все домены (`database`, `file`, `sharedpref`) из cloud-backup и device-transfer.
- `FileProvider` имеет `exported="false"`, `grantUriPermissions="true"`, ограниченные пути (`backups/`, `exports/`).
- `ProgramShareManager.exportProgramToShareFile()` корректно очищает имя файла (`safeSlug`, нет path traversal).
- Все `PendingIntent` используют `PendingIntent.FLAG_IMMUTABLE`.

| ID | Приоритет | Достоверность | Файл | Описание |
|---|---|---|---|---|
| **SEC-01** | P2 | Confirmed | [AndroidManifest.xml](file:///D:/MaterialMyonic/app/src/main/AndroidManifest.xml#L37-L48), [BootCompletedReceiver.kt](file:///D:/MaterialMyonic/app/src/main/java/com/myonic/app/core/notification/BootCompletedReceiver.kt#L20-L27) | `BootCompletedReceiver` имеет `android:exported="true"` без `android:permission` и принимает несистемный action `"android.intent.action.QUICKBOOT_POWERON"`. Любое стороннее приложение может отправить такой Intent и спровоцировать `syncScheduledReminders()` (эффект ограничен, но это лишняя поверхность атаки). |

---

## 12. Database Integrity

- Внешние ключи (`PRAGMA foreign_keys = ON`), `WAL` и `busy_timeout = 5000` включены в [DatabaseModule.kt](file:///D:/MaterialMyonic/app/src/main/java/com/myonic/app/di/DatabaseModule.kt#L62-L66).
- `MIGRATION_1_2` использует `LocalDate.now().toEpochDay()` и удаляет прошлые незавершённые `scheduled_workouts` с `status = 0`. Потенциально поведение зависит от текущей даты устройства на момент обновления.
- Риск `DataBackupManager.restoreSqliteSnapshot()` описан в **FUNC-01**.

---

## 13. Testing

- **JVM-тесты (`testDebugUnitTest`):** `UP-TO-DATE` / `BUILD SUCCESSFUL` (в рамках `testDebugUnitTest assembleRelease`, 3m 44s, 88 задач).
- **Release Lint (`lintVitalRelease`):** пройден без критических ошибок.
- **Проверено на реальном устройстве (`R5CW202P5GR`):** `dumpsys package`, `dumpsys meminfo`, `dumpsys gfxinfo`. (Отдельный прогон `androidTest` в этом раунде не запускался, чтобы не тратить время и не перезаписывать состояние, т. к. исходный код не менялся.)

### Выявленные пробелы в покрытии тестами
1. Нет тестов на повреждённый `configJson` при переключении недели Техасского метода (**COR-01**).
2. Нет тестов на `DataBackupManager.restoreSqliteSnapshot()` с чужой/невалидной SQLite БД (**FUNC-01**).
3. Нет тестов на `DataBackupManager.importJsonFile()` / `importJsonText()` с нарушенными FK и граничными значениями.
4. Нет тестов на паритет переводов `TexasMethodEngine.aux*` с `ExerciseLocalization.seedMap` (**I18N-01**).
5. Нет тестов на пересчёт списка истории при `updateSet` / `deleteSet` в завершённой сессии (**DB-02**).
6. Нет ViewModel / Compose UI тестов (ротация экрана, потеря состояния в `remember`).

---

## 14. Android Compatibility

- `minSdk = 31`, `compileSdk = 36.1`, `targetSdk = 36`.
- `SCHEDULE_EXACT_ALARM` присутствует в манифесте с безопасным fallback на `setAndAllowWhileIdle()` в `MyonicNotificationService.scheduleAlarmCompat()`.
- `enableEdgeToEdge()` и `enableOnBackInvokedCallback="true"` включены.
- Мгновенное переключение языка (`configChanges="locale|layoutDirection"` + `LocaleHelper.wrapActivityContext`) работает без перезапуска Activity.
- `dumpsys package com.myonic.app`: подтверждено `POST_NOTIFICATIONS: granted=true`, `RECEIVE_BOOT_COMPLETED: granted=true`, `VIBRATE: granted=true`.

---

## 15. Build & Dependencies

- **Release-сборка (`assembleRelease` с R8 + `isShrinkResources`):** `BUILD SUCCESSFUL` за 3m 44s; `lintVitalRelease`, `minifyReleaseWithR8`, `optimizeReleaseResources`, `compileReleaseArtProfile` — без ошибок.
- **Размер APK:** `app-debug.apk` — **37.68 МБ**, `app-release-unsigned.apk` — **4.54 МБ**.
- **Предупреждения компилятора в Release:** только известные безвредные `KT-73255` (`@ApplicationContext` в `AppStrings.kt:13`, `DataBackupManager.kt:79`, `AppPreferences.kt:60`); новых предупреждений не обнаружено.
- **Примечание:** в `app/build.gradle.kts` нет `signingConfig` для `release`, поэтому собирается `app-release-unsigned.apk` (ожидаемо для локальной сборки без keystore).
- **Gradle deprecation:** отмечены устаревшие Gradle-фичи для совместимости с Gradle 10 (`--warning-mode all`).
- Стек актуален: AGP `9.1.0`, Kotlin `2.3.20`, KSP `2.3.15`, Hilt `2.61`, Compose BOM `2026.06.01`, Room `2.8.5`, DataStore `1.2.0`, Navigation Compose `2.9.6`, `kotlinx.serialization` `1.10.0`.
- `proguard-rules.pro` покрывает все `@Serializable` пакеты (`data.backup`, `domain.program`, `ui.navigation`).
- Известные безвредные предупреждения: `KT-73255` (`@ApplicationContext`), deprecated `HAPTIC_FEEDBACK_ENABLED`.

---

## 16. Recommendations & План исправлений

Рекомендуемая последовательность (по приоритетам и зависимостям):

1. **Волна 1 — Критичное / Стабильность и данные (P1):**
   - **COR-01:** Обернуть `setCycleWeek()` в `runCatching` + валидировать `configJson` при импорте в `ProgramShareManager`.
   - **FUNC-01:** В `verifySqliteBackup()` проверять `PRAGMA user_version` и наличие таблиц Myonic; после восстановления `.db3` явно пересоздавать/перезапускать процесс до обращения к `MyonicDatabase`.
   - **DB-01:** Заменить 15-дневный цикл `getPlannedWorkoutNamesForDate()` одним батч-запросом `getPlannedWorkoutNamesForRange(start, end)`.
   - **DB-02:** Перевести `observeCompletedSessionList()` на SQL-агрегацию или подписку на `set_entries` + `flowOn(Dispatchers.IO)`.
2. **Волна 2 — Производительность, корректность и UX (P1–P2):**
   - **PERF-01:** Перенести построение `Path` / `Brush` / `PathEffect` в `drawWithCache` в `Charts.kt`.
   - **FUNC-02:** Подставлять имена архивных упражнений в программах и рекордах (`exerciseDao.observeAll()` вместо `observeActive()`).
   - **COR-02 / COR-03:** Останавливать 1 Гц тикер `ActiveWorkoutController` в фоне и устранить гонку alarm vs ticker.
   - **MEM-01 / MEM-02 / MEM-03:** `finally { bitmap.recycle() }`, инвалидация кэшей профиля/замеров, лимит размера в `importJsonFile`.
   - **I18N-01:** Добавить все строки `TexasMethodEngine.aux*` в `ExerciseLocalization.seedMap` и покрыть тестом.
   - **UX-01 / UX-02 / A11Y-01 / A11Y-02:** `rememberSaveable` для форм/диалогов, `Modifier.selectable(..., role = Role.Tab)` в `FloatingBottomDock`, touch target ≥ `48.dp`.
3. **Волна 3 — Полировка (P3, опционально):**
   - **ARCH-01 / ARCH-02 / ARCH-04**, **FUNC-06 / FUNC-07**, **PERF-02 / PERF-03 / PERF-04**, **SEC-01**, **I18N-02 / I18N-03**.

**Что требует дополнительной проверки на реальном устройстве:**
- Повторный замер `dumpsys gfxinfo` на **release-сборке** (R8 + AOT) — чтобы отделить накладные расходы debug от реального Compose jank.
- Проверка поведения таймера отдыха при убийстве процесса (process death) и срабатывания `AlarmManager` в Doze.
- Проверка импорта повреждённого JSON / `.db3` файла.

---

## 17. Final Assessment

**Итоговая оценка: 7.8 / 10 (Сильная бета, близко к production-ready).**
Фундамент чистый (офлайн, zero `GlobalScope`/`runBlocking`, точная математика, аккуратная навигация и R8-правила). После закрытия Волны 1 (`COR-01`, `FUNC-01`, `DB-01`, `DB-02`) и ключевых пунктов Волны 2 (`I18N-01`, `PERF-01`, `A11Y-01/02`) приложение будет соответствовать высокому production-стандарту.
