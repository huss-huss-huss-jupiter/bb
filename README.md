# Blockbench In-Game (Fabric 1.21.4)

Budowanie: zainstaluj JDK 21, w folderze projektu: `gradle build` (albo otwórz w IntelliJ i uruchom Gradle -> build).
Gotowy mod: `build/libs/blockbench-ingame-1.0.0.jar` do folderu `mods` (+ Fabric API).

Otwieranie edytora: **Prawy Ctrl + U** (zamykanie: Esc albo to samo).

## Tryby
- **Edit** – kostki i kości: pozycja, rozmiar, pivot, obrót, UV (box/wolne), gizmo (W/E/R), lista obiektów.
- **Paint** – malowanie po modelu 3D i po teksturze: pędzel, gumka, wiadro, pipeta, paleta, RGB/hex, rozmiar tekstury, import/eksport PNG.
- **Animate** – oś czasu, klatki kluczowe (obrót/pozycja/skala), płynne/liniowe, pętla, odtwarzanie (Spacja). Zmiana wartości lub gizmo = auto-klatka.
- **Display** – podgląd i ustawienia: ręka 3 os./1 os. (L/P), głowa, GUI, ziemia, ramka.

## Pliki
- Zapis/odczyt: `.minecraft/blockbench/*.bbmodel` (otwiera się też w prawdziwym Blockbench).
- Eksport: `resourcepacks/BB_<nazwa>` -> włącz paczkę i `/give @s stick[item_model="bb:<nazwa>"]`.
- Autozapis przy zamknięciu: `blockbench/autosave.bbmodel`.

Skróty: Ctrl+Z / Ctrl+Y, Ctrl+S, Ctrl+D, Del, LPM/PPM obrót kamery, ŚPM przesuwanie, kółko zoom.

## PojavLauncher / telefon
- Edytor otwierasz przyciskiem **Blockbench** w lewym górnym rogu menu pauzy (Esc) lub ekranu tytułowego.
- W grze ustaw **Skala GUI = 1 lub 2** (Opcje > Ustawienia wideo), inaczej panele się nie zmieszczą.
- Kamera palcem: przyciski **Obrót** / **Przesuń** / **+** / **-** w widoku (zamiast PPM/ŚPM/kółka).
- Klatki: przyciski "+ Klatka" i "- Usuń klatkę"; odtwarzanie: przycisk "Odtwórz".
- Budowanie jara bez komputera: wrzuć projekt na GitHub, zakładka Actions > build > pobierz artefakt.

## Przedmioty (jak ItemsAdder, ale z GUI)
- Przycisk **Przedmioty** obok **Blockbench** (menu pauzy / ekran tytułowy) albo "Przedmioty" w pasku edytora.
- Nazwa (kody &a &b...), lore, item bazowy, model z zapisanych, CustomModelData, umiejętności (pocisk, doskok, leczenie, efekt, AOE, komenda).
- Przyciski: Eksport + włącz paczkę (BB_models włącza się sama), /bbgive, /give, Połóż: display, Połóż: item (kopiują komendę do schowka).
- Dane: `.minecraft/blockbench/items.json`.
- Umiejętności działają w świecie jednoosobowym i na serwerze Fabric z tym modem.

## Nowości
- Nowy wygląd (ciemny motyw, zaokrąglone karty), ekran Przedmioty z zakładkami: Ogólne, Opis, Statystyki, Umiejętności, Komendy.
- Klawiatura ekranowa (przycisk "Klaw: ON/OFF") do pisania na telefonie (Pojav).
- Przedmioty: rzadkość, połysk, stack, wytrzymałość, atrybuty, jedzenie; umiejętności: pocisk, doskok, teleport, leczenie, mikstura, AOE, podpalenie, podrzut, kradzież życia, piorun, przywołanie, wiadomość, komenda.
- Nowa tekstura jest domyślnie szara (nie przezroczysta), więc model widać w grze po eksporcie.

## Etap 2
- Uprawnienia: /bbperm give|deny|remove <gracz> <node>, /bbperm list, /bbperm default add|remove <node>; node'y: bb.use, bb.give, bb.log, bb.admin, bb.* oraz własna permisja per przedmiot. OP (poziom 3+) ma wszystko.
- Dziennik aktywności: /bblog [ile] (plik blockbench/activity.log).
- Zakładka One Piece (owoce, moce, animacje), Generator przedmiotów, Serwer (ZIP paczki + SHA-1 do server.properties).
- Edytor: widoki Przód/Tył/Wsch./Zach./Góra/3D, rozciąganie w obie strony (Skala), przesuwanie w płaszczyźnie widoku (kropka środkowa).
