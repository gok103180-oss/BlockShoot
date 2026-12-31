# BlockShoot

Мобильный командный шутер в кубическом стиле для Android. Kotlin и OpenGL ES, без сторонних библиотек.

## Скачать

Откройте раздел Releases и установите `BlockShoot.apk`.

## Что есть

- Режимы: бомба, командный бой, снайперы. Размер команды от 1 до 5.
- Карты: Sandstone, BlockSize, Hangar.
- Боты четырёх уровней сложности.
- Меню с агентом, настройки управления и редактор кнопок.

## Проверка логики без телефона

    kotlinc app/src/main/java/com/blockshoot/core tools/Simulate.kt -include-runtime -d sim.jar
    java -jar sim.jar
