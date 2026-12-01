# Jak działa ranking dopasowań w Foundly

Wyobraź sobie, że ktoś zgłasza zgubienie kluczy z czerwonym brelokiem, a inna osoba zgłasza znalezienie kluczy z czerwoną zawieszką. Foundly porównuje oba ogłoszenia i ocenia, czy warto podsunąć je autorom do sprawdzenia. Im wyższa ocena, tym wyżej para trafia na listę sugestii.

## Które ogłoszenia trafiają do porównania?

Po dodaniu lub edycji zgłoszenia analiza rusza w tle. System zestawia aktywne zgłoszenie o zgubieniu z aktywnym zgłoszeniem o znalezieniu od innej osoby. Model zamienia tekst każdego ogłoszenia na zestaw liczb. System porównuje te zestawy, jeśli odzwierciedlają aktualną treść obu zgłoszeń i powstały przy użyciu tej samej wersji modelu i tych samych zasad przygotowania tekstu. Pary zapisane jako odrzucone są pomijane.

Do rankingu trafiają pary, których podobieństwo treści wynosi co najmniej **0,50 w skali od 0 do 1**. Po spełnieniu tego warunku na kolejność wpływają również miejsce, data i kategoria.

## Co wpływa na ocenę?

Poniższe wagi obowiązują w domyślnej konfiguracji `v1`, gdy dostępne są wszystkie cztery informacje.

| Informacja | Waga | Jak wpływa na ocenę |
| --- | ---: | --- |
| Podobieństwo treści | 60% | Model bierze pod uwagę tytuł, opis i kolor, jeśli został podany. Dzięki temu system może dostrzec podobieństwo między „czerwonym brelokiem” a „czerwoną zawieszką”. |
| Odległość | 20% | Im bliżej zapisanych punktów na mapie, tym wyższa ocena za miejsce. Ten sam punkt daje `1`, a odległość 10 km daje około `0,37`. Ocena spada stopniowo wraz z odległością. |
| Daty zdarzeń | 10% | Znalezienie tego samego dnia daje `1`. Późniejsze znalezienie stopniowo obniża ocenę. Ze względu na możliwą pomyłkę w dacie system daje pełną ocenę również za znalezienie do dwóch dni przed zgubieniem. Przy większej różnicy w tym kierunku ocena spada szybciej. |
| Kategoria | 10% | Dwie takie same konkretne kategorie dają `1`, a dwie różne dają `0`. Jeśli przynajmniej jedno zgłoszenie ma kategorię „Inne”, ta część oceny jest pomijana. |

Gdy brakuje którejś informacji, system liczy średnią ważoną z pozostałych. Na przykład przy kategorii „Inne” dzieli sumę punktów przez `0,90`, czyli łączną wagę treści, miejsca i daty. Pole `evidenceCoverage` pokazuje wtedy `0,90`, czyli że do oceny wykorzystano 90% przewidzianej wagi.

## Przykład z kluczami

Załóżmy, że porównanie treści daje `0,80`, oba zgłoszenia wskazują ten sam punkt i dzień, a kategoria w obu to „Klucze”. Miejsce, data i kategoria dostają po `1`. Wynik pary wynosi **0,88**.

```text
0,60 × 0,80 + 0,20 × 1 + 0,10 × 1 + 0,10 × 1 = 0,88
```

Druga para otrzymuje `0,90` za treść. Miejsca dzieli 10 km, znalezienie nastąpiło 14 dni po zgubieniu, a kategorie się różnią. Jej wynik wyniesie około **0,65**, więc na liście sugestii wyżej znajdzie się pierwsza para. Wynik pomaga zdecydować, które zgłoszenia sprawdzić w pierwszej kolejności. O tym, czy chodzi o ten sam przedmiot, można się przekonać, porównując szczegóły zgłoszeń.

## Gdzie trafiają wyniki?

Domyślnie jedno przeliczenie zapisuje maksymalnie 10 najwyżej ocenionych par. Autor zgłoszenia może pobrać aktualne sugestie przez `GET /api/reports/{id}/matches`. API zwraca je od najwyższej oceny. Lista może być pusta, także w trakcie analizy zgłoszenia.

Szczegóły implementacji i konfiguracji opisuje [dokumentacja backendu](../foundly-backend/README.md#ranking-kandydatów-lostfound).
