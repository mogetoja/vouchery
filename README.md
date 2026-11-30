# Vouchery

Plugin Spigot/Paper (1.18+) na vouchery na rangi i dowolne komendy.

## Komendy

Domyślnie tylko dla OP (uprawnienie `vouchery.admin`).

| Komenda | Opis |
|---|---|
| `/adodajvoucher <id>` | kreator vouchera (tworzenie i edycja) |
| `/dajvoucher <id> [gracz] [ilosc]` | daje voucher |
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

## Pobieranie

[Pobierz vouchery.zip](https://github.com/mogetoja/vouchery/raw/main/vouchery.zip), rozpakuj i wrzuc `Vouchery-1.0.jar` do folderu `plugins`.

Uwaga: ten jar zbudowano na atrapach API i nie byl testowany na serwerze.
