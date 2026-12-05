# FD Immersive Food — аддон к Farmer's Delight (Forge 1.20.1)

Еда и рецепты остаются из Farmer's Delight. Мод меняет только анимацию поедания и вид от первого лица
для: `farmersdelight:hamburger`, `stuffed_pumpkin`, `bone_broth`, `roast_chicken`, `honey_glazed_ham`.

## Что делает
- Рисует Bedrock-модели из пака (с руками игрока) и проигрывает `switchin` (взял в руку) и `eat` (поедание).
- Время поедания растягивается до длины анимации (на клиенте и на сервере — мод нужен на обеих сторонах).
- Ванильное жевание заглушается, укусы звучат в моменты, заданные анимацией (звуки ванильные: в паке их не было).
- Палочки (`kuaizi`) у курицы и ветчины скрыты, как в оригинальных определениях.
- Инвентарь, рецепты и блоки не трогаются.

## Сборка jar (нужен JDK 17)
```
./gradlew build        # Windows: gradlew.bat build
```
Результат: `build/libs/fd-immersive-food-1.20.1-forge-1.0.0.jar` → в папку `mods` вместе с Farmer's Delight.
Без JDK: залить проект на GitHub — Actions (`.github/workflows/build.yml`) соберёт jar (Actions → Artifacts).

## Настройка
- Положение модели в кадре: `ClientEvents.java` (`OFFSET_*`).
- Длительность и такты укусов: `FoodType.java`.
