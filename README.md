<div align="center">

<img src="assets/myonic-logo.svg" width="116" height="116" alt="Myonic Logo" />

# Myonic

**Чистый и быстрый дневник силовых тренировок для Android**

Создан на Kotlin, Jetpack Compose и Material 3.  
Без рекламы, подписок, аккаунтов и облаков.

**Русский** · [English](README.en.md)

<br />

[![Latest Release](https://img.shields.io/github/v/release/AbdulazizMirzakamilov/Myonic?style=flat-square&color=16C7C7&label=release)](https://github.com/AbdulazizMirzakamilov/Myonic/releases/latest)
[![Android](https://img.shields.io/badge/Android-12%2B-3DDC84?style=flat-square&logo=android&logoColor=white)](https://github.com/AbdulazizMirzakamilov/Myonic/releases/latest)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.3-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![License](https://img.shields.io/badge/License-GPL--3.0-0D6266?style=flat-square)](LICENSE)

[**Скачать последнюю версию**](https://github.com/AbdulazizMirzakamilov/Myonic/releases/latest) · [Сообщить о баге](https://github.com/AbdulazizMirzakamilov/Myonic/issues) · [Telegram](https://t.me/amirzakamilov)

</div>

---

## О проекте

**Myonic** создан для спокойной работы в зале: открыл, записал подход, отдохнул, пошёл дальше. Никаких лишних экранов, соцсетей и назойливых баннеров.

> Раньше проект развивался на `.NET MAUI` ([Myonic-MAUI](https://github.com/AbdulazizMirzakamilov/Myonic-MAUI)). Эта версия полностью переписана нативно под Android ради скорости, плавности 120 Гц и современного дизайна Material 3.

## Возможности

| Раздел | Что умеет |
| --- | --- |
| **Расписание и виджет** | Листание недель и месяцев свайпом, индикаторы статусов, перенос и отмена тренировок. Виджет на главный экран показывает ближайшую тренировку, серию недель и кнопку быстрого старта. |
| **Активная тренировка** | Крупные кнопки веса и повторений, подсказки по прошлому разу, слайдер RPE, таймер отдыха с уведомлением и редактирование записанных подходов. |
| **Программы и QR-обмен** | Встроенные и свои упражнения, конструктор с перетаскиванием и дублированием, обмен программами и тренировками через файл или **QR-код** (камера или скриншот из галереи, без интернета). Встроенный **Техасский метод** на 12 или 15 недель. |
| **Прогресс и профиль** | Дашборд атлета с ритмом недели и серией тренировок, история, графики объёма и веса, реальные рекорды по максимальному весу, цели, замеры тела, калькулятор 1ПМ для жима (7 формул) и отправка карточки тренировки (PNG или текст). |
| **Уведомления и стиль** | Напоминания о предстоящей и пропущенной тренировке и о взвешивании. Светлая, тёмная и AMOLED темы, **Material You** по умолчанию, русский и английский языки с переключением без перезапуска. |
| **Приватность и копии** | Все данные хранятся локально на телефоне. Экспорт и восстановление полных копий в JSON и SQLite. |

## Скриншоты

<div align="center">
<table>
  <tr>
    <td align="center" valign="top"><a href="assets/screenshots/01_schedule.png"><img src="assets/screenshots/01_schedule.png" width="195" alt="Расписание" /></a></td>
    <td align="center" valign="top"><a href="assets/screenshots/02_workout.png"><img src="assets/screenshots/02_workout.png" width="195" alt="Активная тренировка" /></a></td>
    <td align="center" valign="top"><a href="assets/screenshots/03_programs.png"><img src="assets/screenshots/03_programs.png" width="195" alt="Программы" /></a></td>
    <td align="center" valign="top"><a href="assets/screenshots/04_texas_method.png"><img src="assets/screenshots/04_texas_method.png" width="195" alt="Техасский метод" /></a></td>
  </tr>
  <tr>
    <td align="center"><sub>Расписание</sub></td>
    <td align="center"><sub>Тренировка</sub></td>
    <td align="center"><sub>Программы</sub></td>
    <td align="center"><sub>Техасский метод</sub></td>
  </tr>
</table>
<table>
  <tr>
    <td align="center" valign="top"><a href="assets/screenshots/05_progress.png"><img src="assets/screenshots/05_progress.png" width="210" alt="Прогресс" /></a></td>
    <td align="center" valign="top"><a href="assets/screenshots/06_profile.png"><img src="assets/screenshots/06_profile.png" width="210" alt="Профиль" /></a></td>
    <td align="center" valign="top"><a href="assets/screenshots/07_settings.png"><img src="assets/screenshots/07_settings.png" width="210" alt="Настройки" /></a></td>
  </tr>
  <tr>
    <td align="center"><sub>Прогресс</sub></td>
    <td align="center"><sub>Профиль</sub></td>
    <td align="center"><sub>Настройки</sub></td>
  </tr>
</table>
</div>

## Установка и обновления

Скачайте свежий APK со страницы [Releases](https://github.com/AbdulazizMirzakamilov/Myonic/releases/latest) и установите на Android 12+.

Новые версии можно получать прямо в приложении: окно обновления автоматически показывает описание на выбранном языке и проверяет контрольную сумму файла. Автопроверку можно отключить в настройках. Интернет нужен только для проверки и загрузки обновлений с GitHub Releases.

## Сборка из исходников

Откройте проект в **Android Studio** (JDK 17+) или соберите через консоль:

```powershell
# Windows (PowerShell)
$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'
$env:ANDROID_HOME = 'C:\Users\Admin\AppData\Local\Android\Sdk'
.\gradlew.bat testDebugUnitTest assembleDebug
```

```bash
# Linux / macOS
./gradlew testDebugUnitTest assembleDebug
```

## Стек

- Kotlin `2.3.20`, Jetpack Compose (BOM `2026.06.01`), Material 3
- Hilt `2.61`, Room `2.8.5`, DataStore, Navigation Compose
- CameraX `1.4.2`, ZXing `3.5.3` (офлайн QR-коды), AppWidget (Material You)
- Архитектура: MVVM / UDF (`core`, `domain`, `data`, `ui`)

## Благодарности

Встроенный шаблон **Техасского метода** (адаптация на 12/15 недель и правила работы с плато) основан на бесплатной программе тренера [**Limar freedom**](https://t.me/fr33domchannel) (Telegram-канал).

## Лицензия

Исходный код приложения распространяется под лицензией **GNU General Public License v3.0 (GPL-3.0)**. Подробности в файле [LICENSE](LICENSE).

<div align="center">
<sub>Сделано для быстрых и осознанных тренировок.</sub>
</div>
