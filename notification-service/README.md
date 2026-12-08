# Powiadomienia o dopasowaniach

`notification-service` to osobna aplikacja Java 21 i Spring Boot. Backend zapisuje `REPORT_MATCH_FOUND` w PostgreSQL w transakcji dodającej nową parę LOST–FOUND. Każdy autor ze zweryfikowanym adresem ma własne zdarzenie. Przeliczenie pary korzysta z istniejącego zapisu, więc mail powstaje raz na autora i parę.

Publisher wysyła zdarzenie do `notifications.email`. Kluczem Kafka jest `eventId`. JSON w wersji `1` zawiera `eventId`, `version`, `type`, `occurredAt`, `matchId`, `recipientEmail`, `reportId` odbiorcy i `matchedReportId`. Odbiorca dostaje link do dopasowań dla swojego ogłoszenia.

Wiadomość zawiera [szablon HTML](src/main/resources/mail/report-match.html) w stylu Foundly oraz wersję tekstową z tym samym linkiem.

## Uruchomienie lokalne

Z katalogu głównego repozytorium i ze skonfigurowanym lokalnym `.env`:

```bash
NOTIFICATIONS_ENABLED=true docker compose --profile app --profile notifications up -d --build
```

Compose tworzy tematy Kafka przez `kafka-init`, kieruje SMTP do MailHoga i trzyma SQLite w wolumenie `notification_delivery`. Wiadomości są widoczne na [127.0.0.1:8025](http://127.0.0.1:8025).

| Zmienna | Działanie |
| --- | --- |
| `NOTIFICATIONS_ENABLED` | Włącza zapis zdarzeń i publisher w backendzie. Domyślnie `false`. |
| `NOTIFICATIONS_MIN_SCORE` | Minimalny końcowy wynik nowej pary, od 0 do 1. Domyślnie `0.90`, wartość startowa do kalibracji przed wysyłką produkcyjną. |
| `NOTIFICATION_SEND_ENABLED` | `true` uruchamia wysyłkę. Przy `false` serwis waliduje i renderuje w osobnej grupie Kafka, bez zajmowania identyfikatorów w SQLite. Samodzielny moduł domyślnie działa w podglądzie, a Compose wysyła lokalnie do MailHoga. |
| `NOTIFICATION_MAX_ATTEMPTS` | Limit prób SMTP z pierwszą wysyłką włącznie. Domyślnie 5. |
| `NOTIFICATION_RETRY_DELAY_SECONDS` | Odstęp przed pierwszym retry. Domyślnie 5 s, podwajany do maksymalnie 60 s. |
| `NOTIFICATION_FRONTEND_URL` | Adres aplikacji używany w linkach. Lokalnie `http://localhost:5173`. |
| `NOTIFICATION_SQLITE_PATH` | Ścieżka do pliku SQLite. W Compose `/app/data/delivery.sqlite`. |
| `KAFKA_BOOTSTRAP_SERVERS` | Adres Kafki. Z hosta `localhost:9092`, w Compose `kafka:19092`. |
| `SMTP_HOST`, `SMTP_PORT`, `SMTP_FROM` | Adres SMTP i nadawca. W Compose SMTP zawsze wskazuje na MailHog. |
| `SMTP_AUTH`, `SMTP_STARTTLS`, `SMTP_USERNAME`, `SMTP_PASSWORD` | Opcje dla samodzielnego wdrożenia z uwierzytelnianiem i STARTTLS. |

Testy modułu z JDK 21:

```bash
mvn -f notification-service/pom.xml test
```

## Dostarczanie i błędy

Uruchamiaj jedną replikę konsumenta wysyłającego i zachowuj wolumen SQLite przy restartach. Przed SMTP serwis utrwala stan `SENDING` dla zdarzenia i danej próby. Status `ACCEPTED` oznacza przyjęcie przez serwer SMTP. Kolejne dostarczenie tego samego zdarzenia przez Kafka pomija wysyłkę.

- Błąd przejściowy trafia do `notifications.email.retry`. SQLite zapisuje numer i najwcześniejszy czas następnej próby.
- Błędne zdarzenie, trwała odmowa SMTP i wyczerpanie prób trafiają do `notifications.email.dlq`. Nagłówek `foundly-email-error` zawiera kod przyczyny.
- Przerwana wysyłka bez potwierdzonego wyniku przy kolejnym odczycie otrzymuje `UNKNOWN` i trafia do DLQ do ręcznej weryfikacji. Przed decyzją o ponowieniu trzeba sprawdzić, czy serwer SMTP przyjął pierwotną wiadomość.

Offset jest zatwierdzany po zapisie wyniku albo po potwierdzonym przekazaniu do retry lub DLQ. Zdarzenia i DLQ zawierają adres odbiorcy, więc trzy tematy Kafka powinny mieć ograniczony dostęp i ustaloną retencję przy wdrożeniu poza środowiskiem lokalnym.
