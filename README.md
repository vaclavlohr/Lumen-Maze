# Lumen Maze

Lumen Maze je arkádová hra pro Android v češtině. Ovládáš průzkumnou sondu a sbíráš světelné body ve třech bludištích. Hlídací drony tě připraví o život, pokud tě zastihnou bez ochrany. Krystal je na několik sekund oslabí a sonda může jejich zásahem získat bonusové body.

- Směr změníš tahem prstu přes bludiště nebo šipkami. Fungují také šipky na klávesnici či D-padu.
- Do hry vstupuješ se třemi životy. Běžný bod přidá 10 bodů, krystal 50 a oslabený dron 200.
- Po sesbírání všech světelných bodů a krystalů se otevře další úroveň. Nejvyšší skóre zůstává uložené v zařízení.
- Aplikace funguje offline a nevyžaduje žádná oprávnění. Podporuje Android 6.0 a novější.

## Sestavení

Otevři kořen projektu v Android Studiu s JDK 17 nebo novějším a Android SDK 35. Zvol zařízení a spustíš hru tlačítkem **Run**.

APK lze sestavit také příkazem `./gradlew assembleDebug` (ve Windows `gradlew.bat assembleDebug`). Výsledný soubor je v `app/build/outputs/apk/debug/app-debug.apk`.
