# FortniteMC (Paper 1.21.4, Java 21)

Build: `mvn clean package` -> `target/FortniteMC-1.0.0.jar` do `plugins/`.
Wymagane: Paper 1.21.4. Opcjonalne (softdepend): ItemsAdder, SkinsRestorer, Citizens (wymagany dla /szafka), Multiverse-Core.

## Szybki start (admin)
1. `/szafkaadmin lobby` - lobby (powrot po szafce i po meczu)
2. `/szafkaadmin camera` - stan tam, gdzie ma byc kamera (patrz na piedestal; kierunek patrzenia sie zapisuje)
3. `/szafkaadmin pedestal` - stan na piedestale (NPC pojawi sie tutaj)
4. `/bradmin bus_start`, `/bradmin bus_end`, `/bradmin zone_center` (arena w osobnym swiecie!)
5. Patrz na blok skrzyni: `/bradmin add_chest`; patrz na blok furgonetki: `/bradmin add_van`
6. `/startmecz` (stop: `/startmecz stop`)

## ItemsAdder
Wszystkie `ia-id` w config.yml sa opcjonalne (fallback-material). Placeholdery ActionBara
(`:fortnite_mouse_left:`, `:fortnite_mouse_right:`, `:fortnite_key_f:`, `:fortnite_key_shift:`)
musisz zdefiniowac jako `font_images` w ItemsAdder; bez nich uzywany jest tekst z `locker.actionbar.plain`.
Model autobusu: `fortnite:bus_bojowy`, karta: `fortnite:reboot_card`.

## Sterowanie
Szafka: LPM poprzedni, PPM nastepny, F kategoria, Shift zapis+wyjscie.
Bron: PPM strzal, F przeladowanie. Leczenie: PPM (przytrzymaj slot).
