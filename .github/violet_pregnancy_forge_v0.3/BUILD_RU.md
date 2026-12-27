# Как собрать jar (пошагово, с нуля)

Мод: `violet_pregnancy` 0.3.0 · Minecraft 1.20.1 · Forge 47.2.20 · Java 17

## 1. Поставить Java 17 (JDK)

Скачай **Eclipse Temurin JDK 17 (x64, .msi)**:
https://adoptium.net/temurin/releases/?version=17

В установщике включи пункты **«Set JAVA_HOME variable»** и **«Add to PATH»**
(обычно они выключены — кликни по ним и выбери *Will be installed on local hard drive*).

Проверка: открой командную строку (`Win+R` → `cmd`) и напиши:

```
java -version
```

Должно вывести `openjdk version "17.x.x"`. Если пишет «не является внутренней или внешней
командой» — переустанови JDK с галочкой PATH или перезапусти консоль.

## 2. Распаковать проект

Распакуй архив в **простую папку без русских букв и пробелов**, например:

```
C:\violetpregnancy
```

Внутри должны лежать `build.gradle`, `gradlew.bat`, `gradlew`, `gradle\`, `src\`.

## 3. Открыть консоль в папке проекта

В Проводнике открой `C:\violetpregnancy`, щёлкни по адресной строке, набери `cmd` и Enter.
(Или `Shift` + ПКМ по пустому месту → «Открыть окно PowerShell здесь».)

## 4. Собрать

В cmd:

```
gradlew.bat build
```

В PowerShell — с точкой и слешем:

```
.\gradlew.bat build
```

Что будет происходить: Gradle 8.1.1 скачает ForgeGradle, Minecraft 1.20.1, маппинги
Mojang и зависимости, декомпилирует игру и соберёт мод. **Первый запуск занимает
10–40 минут** (зависит от интернета/диска), нужно ~5 ГБ свободного места и стабильный
интернет к `services.gradle.org`, `repo1.maven.org`, `maven.minecraftforge.net`,
`libraries.minecraft.net`. Повторные сборки — секунды.

`gradle.properties` уже настроен (`org.gradle.jvmargs=-Xmx3G`), Java 17 обязательна.

## 5. Где готовый jar

После `BUILD SUCCESSFUL`:

```
build\libs\violet_pregnancy-0.3.0.jar
```

Это и есть мод. Файлы с окончанием `-sources.jar` / `-dev.jar` / `-shaded.jar`, если
появятся, не нужны — ставься именно `violet_pregnancy-0.3.0.jar`.

## 6. Установить и запустить

1. Поставь **Forge 47.2.20 для 1.20.1**: https://files.minecraftforge.net/net/minecraftforge/forge/index_1.20.1.html
   → кнопка *Installer* → запусти → **Install client**.
2. Один раз запусти Minecraft в официальном лаунчере, выбрав профиль `forge-1.20.1-47.2.20`
   (он должен появиться в списке установок; если нет — добавь установку → Forge 1.20.1).
3. Нажми `Win+R`, введи `%APPDATA%\.minecraft` и Enter. Зайди в папку `mods`
   (если её нет — создай).
4. Скопируй туда `violet_pregnancy-0.3.0.jar`.
5. Запусти игру через профиль Forge. Мод в списке и загружен.

## Быстрая проверка без установки (для разработки)

```
gradlew.bat runClient
```

Запустит отдельный тестовый Minecraft 1.20.1 прямо с модом из проекта (те же минуты на
первую подготовку). Мир создаётся с нуля при первом запуске.

## Вариант без скачиваний на свой диск (сборка в облаке GitHub)

Если не хочется качать ~1 ГБ и занимать 2–3 ГБ на диске, мод можно собрать на
серверах GitHub (бесплатно, на твоём ПК ничего не качается — только сам jar ~200 КБ):

1. Заведи аккаунт на https://github.com (если нет).
2. Нажми **+ → New repository**, имя любое (например `violet-pregnancy`), **Public**,
   **Create repository**.
3. На странице пустого репозитория: **uploading an existing file** → перетащи туда
   **всё содержимое** распакованной папки проекта (включая скрытые папки `.github`,
   `gradle`, `src`) → **Commit changes**.
4. Вкладка **Actions** → workflow **Build mod jar** (запустится сам, если нет — кнопка
   **Run workflow**). Жди 5–15 минут (первая сборка дольше).
5. Когда зелёная галочка — открой сборку → внизу раздел **Artifacts** →
   скачай `violet_pregnancy-0.3.0.zip`, внутри готовый `violet_pregnancy-0.3.0.jar`.

Файл workflow уже лежит в проекте: `.github/workflows/build.yml`.

## Если что-то упало

- `java -version` не 17 / «Unsupported class file major version» — установлена другая Java,
  переставь Temurin 17 и проверь `JAVA_HOME`.
- «Could not resolve ...» / таймауты — нет доступа к maven-репозиториям (VPN/прокси/файрвол).
- `BUILD FAILED` с ошибками `error: ...` в `src\main\java\...` — это ошибки компиляции мода:
  скопируй весь вывод из консоли (последние 30–50 строк) и пришли — поправлю код.
- Не запускай сборку из папок OneDrive/Google Drive и из путей с кириллицей.
