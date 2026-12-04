# Vouchery

Plugin Spigot/Paper (1.18+) na vouchery na rangi i dowolne komendy.

## Komendy

Domyślnie tylko dla OP (uprawnienie `vouchery.admin`).

| Komenda | Opis |
|---|---|
| `/adodajvoucher <id>` | kreator vouchera (tworzenie i edycja) |
| `/dajvoucher <id> [gracz] [ilosc]` | daje voucher |
| `/customvoucher <ranga> <czas>` | kopia vouchera z reki z podmieniona rangą i czasem |
| `/usunvoucher <id>` | usuwa voucher |

## Użycie

W kreatorze ustawiasz nazwę, lore i komendy albo klikasz gotowy przedmiot w swoim ekwipunku.
Gracz używa vouchera prawym przyciskiem, a konsola wykonuje komendy.
`<gracz>` zamienia się na nick osoby, która użyła vouchera, np.:

    lp user <gracz> parent add vip

Dane zapisują się w `plugins/Vouchery/vouchery.yml`.

## Budowanie

    mvn package

Gotowy plik będzie w `target/Vouchery-1.0.jar`.

## Custom voucher

1. W kreatorze zrób wzór. W nazwie i lore wpisz `{ranga}` i `{czas}`, np. `&6&lVoucher &c{ranga} &7na &f{czas}`,
   a komendę ustaw np. `lp user <gracz> parent addtemp <ranga> <czas>`.
2. Trzymaj wzór w ręce i wpisz `/customvoucher vip 30d`.
3. Dostajesz kopię z kolorami wzoru, rangą `VIP` i czasem `30d`. Po użyciu konsola wykona `lp user <gracz> parent addtemp vip 30d`.

## Pobieranie

[Pobierz vouchery.zip](https://github.com/mogetoja/vouchery/raw/main/vouchery.zip), rozpakuj i wrzuć `Vouchery-1.1.jar` do folderu `plugins`.

Uwaga: ten jar zbudowano na atrapach API i nie był testowany na serwerze.
