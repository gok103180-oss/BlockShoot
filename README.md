# BlockShoot

Мобильный командный шутер в кубическом стиле для Android. Kotlin и OpenGL ES, без сторонних библиотек.

## Скачать

Откройте раздел Releases и установите `BlockShoot.apk`.

## Что есть

- Режимы: бомба, командный бой, снайперы. Размер команды от 1 до 5.
- Карты: Sandstone, BlockSize, Hangar.
- Боты четырёх уровней сложности.
- Меню с агентом и инвентарь: 13 стволов, нож с четырьмя расцветками и четыре расцветки формы, всё бесплатно.
- Вид от первого лица с руками, перезарядка и удары ножом.
- Фототекстуры на картах.
- Управление со слотами оружия, настройки и редактор кнопок.

## Проверка логики без телефона

    kotlinc app/src/main/java/com/blockshoot/core tools/Simulate.kt -include-runtime -d sim.jar
    java -jar sim.jar

## Ресурсы

Всё под CC0.

- Солдат, руки, оружие, нож, гранаты: [JedBorseth/shooter](https://github.com/JedBorseth/shooter). Основа: Stein Games (Free Classic Weapons Pack), 3dmodelscc0 (M4A1), MakeHuman, анимации Quaternius.
- Текстуры карт: [Poly Haven](https://polyhaven.com).

`tools/import_models.py` переводит модели в формат игры, `tools/build_assets.py` готовит текстуры карт.
