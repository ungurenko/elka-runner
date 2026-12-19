# Ёлка-раннер — 3D-раннер для Android TV

Весёлый чувак на сноуборде мчится по круговой трассе вокруг огромной новогодней ёлки
с гирляндами и золотой звездой. На фоне — заснеженные горы на закате, хвойный лес и
падающий снег. Управление — обычным пультом ТВ.

![Геймплей](screenshots/gameplay.png)

| Меню | Как играть | Финал заезда |
|---|---|---|
| ![Меню](screenshots/menu.png) | ![Как играть](screenshots/howto.png) | ![Финал](screenshots/gameover.png) |

## Готовый APK

`ElkaRunner-v1.0.apk` (3,2 МБ) лежит в корне репозитория и прикреплён к релизу
[v1.0.0](https://github.com/ungurenko/elka-runner/releases/tag/v1.0.0). Подписан
debug-ключом разработчика. Пакет `com.ungurenko.elkarunner`, Android 8.0+ (API 26),
targetSdk 34, ландшафт, `LEANBACK_LAUNCHER` + `LAUNCHER` (появится в списке приложений ТВ).

### Установка на телевизор

- **Телевизор с ADB по Wi-Fi** (например, Tuvio):
  ```bash
  adb connect <IP_телевизора>:5555
  adb -s <IP_телевизора>:5555 install -r ElkaRunner-v1.0.apk
  ```
- **Яндекс ТВ** (ADB закрыт): положить APK рядом со страницей-загрузчиком и открыть её
  в браузере телевизора с локального HTTP-сервера Mac (`python3 -m http.server 8000`),
  скачать APK и установить.
- **Эмулятор Android TV**: `adb install -r ElkaRunner-v1.0.apk`, затем
  `adb shell am start -n com.ungurenko.elkarunner/.MainActivity`.

## Управление пультом

| Кнопка | В игре | В меню |
|---|---|---|
| Влево / Вверх | полоса ближе к ёлке | навигация |
| Вправо / Вниз | полоса дальше от ёлки | навигация |
| OK / Центр | прыжок | выбор |
| Back | пауза | назад / выход |
| MediaPlayPause | пауза | старт заезда |

Правила: объезжай снеговиков, подарки и ледяные глыбы (или перепрыгивай их),
собирай золотые звёзды. Три жизни, скорость растёт с дистанцией, рекорд сохраняется
в `SharedPreferences`.

## Стек и почему он лёгкий

- **Java 17 + Android SDK, без единой сторонней библиотеки**: только `Activity`,
  `GLSurfaceView`, `MediaPlayer`, `SoundPool`, `SharedPreferences`. Ни движка, ни
  AndroidX, ни Kotlin-рантайма.
- **OpenGL ES 2.0**, 6 маленьких шейдеров. Весь статический мир (снег, трасса, бортики,
  ёлка, подарки, лес, сугробы) запечён в 3 VBO; препятствия, звёзды и персонаж рисуются
  матрицами без пересборки буферов; снег (560 точек) и гирлянда (340 точек) считаются
  на GPU. Ноль аллокаций в кадре.
- **Адаптивное разрешение**: рендер 1280×720, при средней частоте ниже 44 fps масштаб
  автоматически снижается (1.0 → 0.86 → 0.70) и ТВ растягивает кадр.
- **Текстуры**: одна панорама гор 2048×1024 (equirect-купол) + процедурные
  текстуры точек/свечения; вся остальная графика — вершинные цвета.

Замеры на эмуляторе Android TV 14 (1920×1080, программный GPU SwiftShader):
**55–60 fps** в меню и в заезде, **PSS ≈ 32 МБ** (RSS ≈ 149 МБ вместе с графикой),
APK **3,16 МБ** (3 164 880 байт). На реальном ТВ с аппаратным GPU нагрузка будет ниже.

## Сборка

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@17
export ANDROID_HOME=/opt/homebrew/share/android-commandlinetools
./gradlew assembleRelease
# APK: app/build/outputs/apk/release/app-release.apk
```
AGP 8.5.2, Gradle 8.9, compileSdk 34, minSdk 26, R8 + shrinkResources.

## Структура

```
ElkaRunner-v1.0.apk         готовый APK
PLAN.md                     план и критерии готовности
screenshots/                скриншоты с эмулятора Android TV
app/src/main/java/com/ungurenko/elkarunner/
  MainActivity.java         Activity, immersive-режим, ввод с пульта, состояния, рекорд
  GameView.java             GLSurfaceView, игровой цикл, очередь ввода, адаптивное разрешение
  GameRenderer.java         отрисовка: купол-панорама, мир, препятствия, герой, тени, снег, гирлянды
  GameState.java            логика: полосы, прыжок, волны препятствий, звёзды, жизни, очки
  WorldBuilder.java         геометрия мира: земля, трасса, ёлка, подарки, лес, панорама, огни
  CharacterBuilder.java     чувак на сноуборде, снеговик, подарки, льдина, звезда
  MeshBuilder.java / Mesh.java / TexMesh.java / PointCloud.java  меши и VBO
  Shaders.java              GLSL ES 1.00 шейдеры
  Texture.java              загрузка PNG из assets, процедурные текстуры
  Hud.java                  HUD, подсказка, меню, пауза, финал (нативные View)
  Sfx.java                  SoundPool + MediaPlayer (музыка с зацикливанием)
app/src/main/assets/
  textures/mountains.png    панорама гор (Z-Image Turbo + бесшовная склейка)
  audio/music.ogg           фоновая музыка 57,5 с, бесшовный луп (ACE Music, seed 71)
  audio/*.ogg               jump, star, hit, ui, over, go (синтез на numpy)
app/src/main/res/           иконки mipmap-*, баннер ТВ 640×360, строки, тема
assets-src/                 исходники ассетов: скрипты и мастера (art/, audio/)
```

## Ассеты

- Панорама гор, баннер ТВ и иконка — локальная модель **Z-Image Turbo**; бесшовность
  панорамы и вёрстка баннера/иконок — скрипты `assets-src/art/make_panorama.py`,
  `make_banner_icon.py`.
- Музыка — локальный **ACE Music** (MLX, seed 71, 60 с → бесшовный луп 57,527 с,
  −14 LUFS, OGG Vorbis 132 кбит/с), детали в `assets-src/audio/REPORT.md`.
- SFX — синтез на numpy (`assets-src/audio/make_audio.py`).
