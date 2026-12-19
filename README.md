# HackBank MVP — демо-онлайн-банк на Java

REST API демо-онлайн-банка для хакатона: регистрация и JWT-авторизация, счета в RUB/USD/EUR, mock-пополнение, атомарные переводы своим и чужим счетам, история операций с пагинацией и фильтрами, admin API и Swagger/OpenAPI.

> **Это не реальный банк.** Все данные и операции — моковые: нет реальных платежей, персональных данных, PCI DSS, ЦБ РФ, 2FA/SMS, кредитов, вкладов, карт и мобильного приложения. Проект создан как демо для хакатона.

## Стек

- **Java 21**, **Maven 3.9+**
- **Spring Boot 3.5.13**: Web, Data JPA, Security, Validation
- **H2** — файловая БД по умолчанию (`./data/hackbank`), нулевая настройка для демо
- **JWT** (`jjwt 0.12.6`, HS256) + **BCrypt** для паролей
- **Springdoc OpenAPI / Swagger UI 2.8.17**
- **JUnit 5 + MockMvc** для интеграционных тестов

## Что реализовано

### Must have

| Пункт ТЗ | Реализация |
|---|---|
| Регистрация по email + пароль (BCrypt) | `POST /api/v1/auth/register`; пароль хранится только как BCrypt-хеш; роль при самостоятельной регистрации всегда `USER` |
| Логин, выдача JWT | `POST /api/v1/auth/login`; access token HS256, срок жизни настраивается (`86400` сек по умолчанию) |
| Роли `USER`, `ADMIN` | Роль в JWT и в БД; admin-эндпоинты закрыты `hasRole("ADMIN")`; `ADMIN` создаётся только сидером/вручную |
| Список своих счетов (`id`, номер, баланс, валюта) | `GET /api/v1/accounts` |
| Создание счёта RUB/USD/EUR с моковым номером | `POST /api/v1/accounts`; уникальный 20-значный номер `40817...` |
| Пополнение счёта (mock) | `POST /api/v1/accounts/{accountId}/top-up`; без платёжного провайдера, создаёт CREDIT-запись |
| Перевод между своими счетами | `POST /api/v1/transfers` с `toAccountNumber` своего второго счёта |
| Перевод другому пользователю по номеру счёта/email | `POST /api/v1/transfers` с `toAccountNumber` или `toEmail` |
| Проверка достаточности средств | 422 `Insufficient funds`; балансы и история не меняются |
| Транзакционность (списание + зачисление атомарно) | Один `@Transactional` метод: `SELECT ... FOR UPDATE` обоих счетов в детерминированном порядке + обе записи истории в той же транзакции |
| История операций по счёту (пагинация) | `GET /api/v1/accounts/{accountId}/transactions?page=&size=`; новые операции первыми |
| Фильтр по типу (`DEBIT`/`CREDIT`) и дате | `type=DEBIT|CREDIT`, `from=...`, `to=...` (включительно, ISO-8601 instant) |
| Админ-панель (API): список пользователей | `GET /api/v1/admin/users` |
| Блокировка пользователя | `PATCH /api/v1/admin/users/{userId}/block` и `/unblock`; блокировка действует сразу, даже для уже выданного JWT |
| Swagger/OpenAPI | `/swagger-ui.html` (UI), `/v3/api-docs` (OpenAPI JSON), JWT-схема `bearerAuth` |

### Won't have (сознательно не делаем)

- реальные платёжные шлюзы;
- 2FA, SMS;
- кредиты, вклады, карты;
- мобильное приложение.

## Быстрый старт

Требования: **JDK 21** и **Maven 3.9+** (или IntelliJ IDEA со встроенным Maven).

```bash
cd online-bank-java
mvn spring-boot:run
```

Сервис поднимется на `http://localhost:8081`:

- **Корень сайта**: http://localhost:8081/ — перенаправляет на Swagger UI (сам по себе `/` не является UI и без токена не отдаёт данные)
- **Swagger UI**: http://localhost:8081/swagger-ui.html
- **OpenAPI JSON**: http://localhost:8081/v3/api-docs
- **Health check**: http://localhost:8081/api/v1/health

База данных H2 хранится в файле `./data/hackbank.mv.db` и переживает перезапуск. Чтобы начать с чистой демо-базы, остановите приложение и удалите каталог `data/`:

```bash
rm -rf data
```

Сборка JAR и запуск:

```bash
mvn clean package
java -jar target/online-bank-1.0.0.jar
```

### Демо-пользователи

Создаются автоматически при первом запуске на пустой БД (`SEED_ENABLED=true` по умолчанию):

| Email | Пароль | Роль | Счета при старте |
|---|---|---|---|
| `admin@bank.local` | `Admin12345!` | `ADMIN` | нет |
| `demo@bank.local` | `Demo12345!` | `USER` | `RUB` — `50000.00`, `USD` — `1000.00` |
| `alice@bank.local` | `Alice12345!` | `USER` | `RUB` — `15000.00` |

Начальные балансы создаются как mock-пополнения, поэтому в истории каждого счёта есть честная CREDIT-запись `Initial demo balance`.

Пароли и email сидера можно переопределить переменными окружения (см. таблицу ниже). Для любого публичного демо обязательно задайте свои `JWT_SECRET` и `SEED_*_PASSWORD`.

### Переменные окружения

| Переменная | По умолчанию | Назначение |
|---|---|---|
| `PORT` | `8081` | Порт HTTP-сервера |
| `DB_URL` | `jdbc:h2:file:./data/hackbank;DB_CLOSE_ON_EXIT=FALSE;LOCK_TIMEOUT=10000` | JDBC URL; для другой СУБД добавьте её драйвер в `pom.xml` |
| `DB_USERNAME` | `sa` | Пользователь БД |
| `DB_PASSWORD` | пусто | Пароль БД |
| `JWT_SECRET` | демо-значение из `application.yml` | Секрет подписи JWT, **минимум 32 байта**; приложение не стартует с более коротким |
| `JWT_EXPIRATION_SECONDS` | `86400` | Время жизни access token, секунды |
| `SEED_ENABLED` | `true` | Создавать ли демо-данные при старте |
| `SEED_ADMIN_EMAIL` / `SEED_ADMIN_PASSWORD` | `admin@bank.local` / `Admin12345!` | Учётная запись администратора |
| `SEED_DEMO_EMAIL` / `SEED_DEMO_PASSWORD` | `demo@bank.local` / `Demo12345!` | Первый демо-клиент |
| `SEED_ALICE_EMAIL` / `SEED_ALICE_PASSWORD` | `alice@bank.local` / `Alice12345!` | Второй демо-клиент |

## API

Все защищённые запросы передают заголовок:

```http
Authorization: Bearer <JWT>
```

| Метод | Путь | Доступ | Описание |
|---|---|---|---|
| `GET` | `/` | публичный | Редирект `302` на `/swagger-ui.html` |
| `GET` | `/api/v1/health` | публичный | Проверка состояния |
| `POST` | `/api/v1/auth/register` | публичный | Регистрация `USER`, сразу возвращает JWT |
| `POST` | `/api/v1/auth/login` | публичный | Логин, возвращает JWT |
| `GET` | `/api/v1/auth/me` | `USER`/`ADMIN` | Текущий профиль |
| `GET` | `/api/v1/accounts` | `USER`/`ADMIN` | Список **своих** счетов |
| `POST` | `/api/v1/accounts` | `USER`/`ADMIN` | Открыть счёт `RUB`, `USD` или `EUR` |
| `POST` | `/api/v1/accounts/{accountId}/top-up` | владелец счёта | Mock-пополнение |
| `GET` | `/api/v1/accounts/{accountId}/transactions` | владелец счёта | История операций: пагинация, фильтры |
| `POST` | `/api/v1/transfers` | `USER`/`ADMIN` | Перевод своим или чужим счетам |
| `GET` | `/api/v1/admin/users` | `ADMIN` | Список всех пользователей |
| `PATCH` | `/api/v1/admin/users/{userId}/block` | `ADMIN` | Заблокировать пользователя |
| `PATCH` | `/api/v1/admin/users/{userId}/unblock` | `ADMIN` | Разблокировать пользователя |

### Аутентификация

`POST /api/v1/auth/register`

```json
{
  "email": "ivan@example.com",
  "password": "StrongPass123!"
}
```

`POST /api/v1/auth/login`

```json
{
  "email": "ivan@example.com",
  "password": "StrongPass123!"
}
```

Оба возвращают `201`/`200` и тело:

```json
{
  "token": "eyJhbGciOiJIUzI1NiJ9...",
  "tokenType": "Bearer",
  "expiresIn": 86400,
  "user": {
    "id": "2f1c4a8e-6a1b-4f0e-9a1e-6d6f0f6a9b10",
    "email": "ivan@example.com",
    "role": "USER",
    "blocked": false,
    "createdAt": "2026-12-19T10:15:30.123456Z"
  }
}
```

Особенности:

- email нормализуется к нижнему регистру и обрезается по краям; `Ivan@Example.com` и `ivan@example.com` — один пользователь;
- пароль: 8–72 символа и не более 72 байт в UTF-8 (ограничение BCrypt), хранится только BCrypt-хеш;
- при регистрации роль всегда `USER`; передать `"role": "ADMIN"` нельзя;
- заблокированный пользователь получает `403 USER_BLOCKED` и при логгине, и при использовании ранее выданного JWT.

### Счета

`POST /api/v1/accounts`

```json
{ "currency": "RUB" }
```

Ответ `201`:

```json
{
  "id": "8b1c4a8e-6a1b-4f0e-9a1e-6d6f0f6a9b10",
  "accountNumber": "40817012345678901234",
  "balance": "0.00",
  "currency": "RUB",
  "createdAt": "2026-12-19T10:15:30.123456Z"
}
```

- поддерживаются только `RUB`, `USD`, `EUR`; другая валюта — `400 INVALID_REQUEST`;
- номер счёта — уникальный моковый 20-значный (`40817` + 15 цифр);
- `GET /api/v1/accounts` возвращает только счета текущего пользователя, от старых к новым; чужие счета не видны.

`POST /api/v1/accounts/{accountId}/top-up`

```json
{
  "amount": 2500.00,
  "description": "Cash at mock ATM"
}
```

Ответ `200` — созданная CREDIT-запись истории:

```json
{
  "id": "9e2d...",
  "operationId": "0d1c...",
  "accountId": "8b1c4a8e-6a1b-4f0e-9a1e-6d6f0f6a9b10",
  "type": "CREDIT",
  "amount": "2500.00",
  "currency": "RUB",
  "balanceAfter": "2500.00",
  "counterpartyAccountNumber": null,
  "description": "Cash at mock ATM",
  "createdAt": "2026-12-19T10:20:00.123456Z"
}
```

- пополнение возможно только владельцем счёта; чужой/несуществующий счёт — `404 NOT_FOUND`;
- сумма: от `0.01` до `999999999999999.99`, не более 2 знаков после запятой; округление не выполняется;
- `description` необязателен (до 255 символов), по умолчанию `Mock top-up`.

### Переводы

`POST /api/v1/transfers`

```json
{
  "fromAccountId": "8b1c4a8e-6a1b-4f0e-9a1e-6d6f0f6a9b10",
  "toAccountNumber": "40817987654321012345",
  "amount": 1500.00,
  "description": "Dinner split"
}
```

или другому пользователю по email:

```json
{
  "fromAccountId": "8b1c4a8e-6a1b-4f0e-9a1e-6d6f0f6a9b10",
  "toEmail": "alice@bank.local",
  "amount": 1500.00
}
```

Ответ `201`:

```json
{
  "operationId": "3a7f...",
  "fromAccount": {
    "id": "8b1c4a8e-6a1b-4f0e-9a1e-6d6f0f6a9b10",
    "accountNumber": "40817012345678901234",
    "balance": "48500.00",
    "currency": "RUB",
    "createdAt": "2026-12-19T10:15:30.123456Z"
  },
  "toAccount": {
    "id": "1c2d...",
    "accountNumber": "40817987654321012345",
    "balance": "1500.00",
    "currency": "RUB",
    "createdAt": "2026-12-19T10:17:00.000000Z"
  },
  "amount": "1500.00",
  "currency": "RUB",
  "description": "Dinner split",
  "createdAt": "2026-12-19T10:25:00.123456Z"
}
```

Правила перевода:

- `fromAccountId` — обязательно счёт текущего пользователя; чужой/несуществующий счёт маскируется под `404 NOT_FOUND`;
- нужно указать **ровно один** получатель: `toAccountNumber` (20 цифр) или `toEmail`;
- **перевод между своими счетами**: укажите `toAccountNumber` своего второго счёта (можно и `toEmail` своего email — тогда выберется ваш единственный *другой* счёт в валюте источника);
- **другому пользователю по номеру счёта**: `toAccountNumber` любого чужого счёта;
- **другому пользователю по email**: выбирается счёт получателя в валюте счёта-источника. Если у получателя несколько счетов в этой валюте — `409 CONFLICT` с просьбой указать `toAccountNumber`; если счёта в этой валюте нет — `422 UNPROCESSABLE_ENTITY`;
- перевод на тот же самый счёт — `400 BAD_REQUEST`;
- **кросс-валютные переводы не поддерживаются**: валюта счёта-источника и счёта-получателя должна совпадать, иначе `422 UNPROCESSABLE_ENTITY`; балансы не меняются;
- при недостатке средств — `422 UNPROCESSABLE_ENTITY` (`Insufficient funds`), списания и записи истории не создаются;
- перевод заблокированному получателю отклоняется `422` (`Recipient is blocked`);
- все суммы — `BigDecimal` с 2 знаками после запятой, без округления;
- **атомарность и конкурентность**: списание, зачисление и две записи истории выполняются в одной транзакции БД; оба счёта блокируются `SELECT ... FOR UPDATE` в порядке возрастания `id` (защита от deadlock), поэтому параллельные переводы не теряют обновления и не уводят баланс в минус;
- у перевода две записи в истории (DEBIT у источника, CREDIT у получателя) с общим `operationId`.

### История операций

`GET /api/v1/accounts/{accountId}/transactions`

| Параметр | Обязателен | Описание |
|---|---|---|
| `type` | нет | `DEBIT` (списание) или `CREDIT` (зачисление); иное значение — `400` |
| `from` | нет | Начало диапазона включительно, ISO-8601 instant, например `2026-12-19T00:00:00Z` |
| `to` | нет | Конец диапазона включительно, ISO-8601 instant |
| `page` | нет | Номер страницы с `0`, по умолчанию `0` |
| `size` | нет | Размер страницы `1..100`, по умолчанию `20` |

- сортировка — от новых к старым (`createdAt desc`);
- `DEBIT` — деньги ушли со счёта, `CREDIT` — пришли; сумма в записи всегда положительная;
- `from > to` — `400 BAD_REQUEST`; некорректная дата/тип — `400`;
- чужой или несуществующий счёт — `404 NOT_FOUND`.

Пример ответа:

```json
{
  "content": [
    {
      "id": "b1e2...",
      "operationId": "3a7f...",
      "accountId": "8b1c4a8e-6a1b-4f0e-9a1e-6d6f0f6a9b10",
      "type": "DEBIT",
      "amount": "1500.00",
      "currency": "RUB",
      "balanceAfter": "48500.00",
      "counterpartyAccountNumber": "40817987654321012345",
      "description": "Dinner split",
      "createdAt": "2026-12-19T10:25:00.123456Z"
    }
  ],
  "page": 0,
  "size": 20,
  "totalElements": 1,
  "totalPages": 1,
  "first": true,
  "last": true
}
```

### Admin API

Все методы требуют JWT пользователя с ролью `ADMIN`; обычный `USER` получает `403 FORBIDDEN`.

- `GET /api/v1/admin/users` — список всех пользователей (`id`, `email`, `role`, `blocked`, `createdAt`), без хешей паролей.
- `PATCH /api/v1/admin/users/{userId}/block` — заблокировать пользователя (идемпотентно). Ответ — обновлённый профиль с `"blocked": true`.
- `PATCH /api/v1/admin/users/{userId}/unblock` — разблокировать (идемпотентно).
- Администратор не может заблокировать сам себя — `400 BAD_REQUEST`.
- Блокировка действует **немедленно**: JWT-фильтр на каждом запросе загружает пользователя из БД и отклоняет заблокированного с `403 USER_BLOCKED`. После разблокировки ранее выданный токен снова работает (пока не истёк срок).
- Заблокированный пользователь не может логиниться, открывать счета, пополнять их, переводить, смотреть историю; входящие переводы ему тоже отклоняются.

### Ошибки

Единый формат:

```json
{
  "timestamp": "2026-12-19T10:30:00.000Z",
  "status": 400,
  "error": "Bad Request",
  "code": "VALIDATION_ERROR",
  "message": "Validation failed",
  "path": "/api/v1/auth/register",
  "fieldErrors": {
    "email": "must be a valid email address"
  }
}
```

`fieldErrors` присутствует только у ошибок валидации. Основные коды:

| HTTP | `code` | Когда |
|---|---|---|
| 400 | `VALIDATION_ERROR` | Ошибки Bean Validation (email, пароль, сумма, обязательные поля) |
| 400 | `INVALID_REQUEST` | Битый JSON, неизвестная валюта/тип операции, неверный UUID/дата |
| 400 | `BAD_REQUEST` | Нарушение бизнес-правил запроса (оба/ни один получатель, тот же счёт, блокировка себя) |
| 401 | `UNAUTHORIZED` | Нет/невалиден/истёк JWT или неверный email/пароль |
| 403 | `FORBIDDEN` | Нет роли `ADMIN` для admin API |
| 403 | `USER_BLOCKED` | Пользователь заблокирован |
| 404 | `NOT_FOUND` | Счёт/пользователь/получатель не найден (включая чужие счета) |
| 409 | `CONFLICT` | Email уже занят; неоднозначный выбор счёта получателя по email |
| 422 | `UNPROCESSABLE_ENTITY` | Недостаточно средств, кросс-валютный перевод, заблокированный получатель, превышен лимит баланса |
| 500 | `INTERNAL_ERROR` | Непредвиденная ошибка сервера |

## Сквозной пример (curl)

Нужны `curl` и `jq`. Приложение запущено на `http://localhost:8081`.

```bash
BASE=http://localhost:8081

# 1. Логин демо-клиента и администратора
DEMO_TOKEN=$(curl -s -X POST "$BASE/api/v1/auth/login" \
  -H "Content-Type: application/json" \
  -d '{"email":"demo@bank.local","password":"Demo12345!"}' | jq -r .token)

ADMIN_TOKEN=$(curl -s -X POST "$BASE/api/v1/auth/login" \
  -H "Content-Type: application/json" \
  -d '{"email":"admin@bank.local","password":"Admin12345!"}' | jq -r .token)

# 2. Свои счета
curl -s "$BASE/api/v1/accounts" -H "Authorization: Bearer $DEMO_TOKEN" | jq

RUB_ID=$(curl -s "$BASE/api/v1/accounts" -H "Authorization: Bearer $DEMO_TOKEN" \
  | jq -r '.[] | select(.currency=="RUB") | .id' | head -n1)

# 3. Открыть ещё один RUB-счёт и пополнить его (mock)
RUB2=$(curl -s -X POST "$BASE/api/v1/accounts" \
  -H "Authorization: Bearer $DEMO_TOKEN" -H "Content-Type: application/json" \
  -d '{"currency":"RUB"}')
RUB2_ID=$(echo "$RUB2" | jq -r .id)
RUB2_NUMBER=$(echo "$RUB2" | jq -r .accountNumber)

curl -s -X POST "$BASE/api/v1/accounts/$RUB2_ID/top-up" \
  -H "Authorization: Bearer $DEMO_TOKEN" -H "Content-Type: application/json" \
  -d '{"amount":2500.00,"description":"Mock cash deposit"}' | jq

# 4. Перевод между своими счетами (RUB -> RUB2 по номеру счёта)
curl -s -X POST "$BASE/api/v1/transfers" \
  -H "Authorization: Bearer $DEMO_TOKEN" -H "Content-Type: application/json" \
  -d "{\"fromAccountId\":\"$RUB_ID\",\"toAccountNumber\":\"$RUB2_NUMBER\",\"amount\":1000.00,\"description\":\"To my savings\"}" | jq

# 5. Перевод другому пользователю по email (Alice, RUB)
curl -s -X POST "$BASE/api/v1/transfers" \
  -H "Authorization: Bearer $DEMO_TOKEN" -H "Content-Type: application/json" \
  -d "{\"fromAccountId\":\"$RUB_ID\",\"toEmail\":\"alice@bank.local\",\"amount\":1500.00,\"description\":\"Dinner split\"}" | jq

# 6. История операций: пагинация и фильтры
curl -s "$BASE/api/v1/accounts/$RUB_ID/transactions?page=0&size=5" \
  -H "Authorization: Bearer $DEMO_TOKEN" | jq
curl -s "$BASE/api/v1/accounts/$RUB_ID/transactions?type=DEBIT&from=2026-01-01T00:00:00Z&page=0&size=10" \
  -H "Authorization: Bearer $DEMO_TOKEN" | jq

# 7. Проверка ошибки: недостаточно средств (422)
curl -s -X POST "$BASE/api/v1/transfers" \
  -H "Authorization: Bearer $DEMO_TOKEN" -H "Content-Type: application/json" \
  -d "{\"fromAccountId\":\"$RUB_ID\",\"toEmail\":\"alice@bank.local\",\"amount\":999999999.00}" | jq

# 8. Admin API: список пользователей, блокировка и разблокировка
curl -s "$BASE/api/v1/admin/users" -H "Authorization: Bearer $ADMIN_TOKEN" | jq

DEMO_USER_ID=$(curl -s "$BASE/api/v1/admin/users" -H "Authorization: Bearer $ADMIN_TOKEN" \
  | jq -r '.[] | select(.email=="demo@bank.local") | .id')

curl -s -X PATCH "$BASE/api/v1/admin/users/$DEMO_USER_ID/block" \
  -H "Authorization: Bearer $ADMIN_TOKEN" | jq
# Теперь запросы с $DEMO_TOKEN возвращают 403 USER_BLOCKED
curl -s "$BASE/api/v1/accounts" -H "Authorization: Bearer $DEMO_TOKEN" | jq

curl -s -X PATCH "$BASE/api/v1/admin/users/$DEMO_USER_ID/unblock" \
  -H "Authorization: Bearer $ADMIN_TOKEN" | jq
```

## Тесты

```bash
mvn test
```

В проекте **30 интеграционных и конкурентных тестов** (JUnit 5, MockMvc, H2 in-memory):

- регистрация/логин, BCrypt-хеш, запрет самовыдачи `ADMIN`, JWT (отсутствует/битый/подделанный/истёкший), `/auth/me`;
- admin API: список пользователей, доступ только `ADMIN`, блокировка/разблокировка, немедленное действие на существующий JWT, запрет самоблокировки;
- счета: RUB/USD/EUR, уникальные 20-значные номера, изоляция счетов между пользователями, валидация;
- mock-пополнение: CREDIT-запись, баланс, запрет чужого счёта, невалидные суммы;
- переводы: своим счетам, другому по номеру и email, неоднозначность email, отсутствие счёта в валюте, недостаточно средств, кросс-валюта, тот же счёт, чужие счета, заблокированный получатель, валидация;
- история: пагинация, порядок «новые первыми», фильтры `type`, `from`, `to` (включительно) и их комбинации, чужие счета, некорректные параметры;
- атомарность под нагрузкой: 8 параллельных переводов с баланса `500.00` по `100.00` → ровно 5 успешных, 3 `Insufficient funds`, итоговый баланс `0.00`/`500.00`, 5 пар согласованных DEBIT/CREDIT-записей; встречные переводы не приводят к deadlock;
- Swagger/OpenAPI: наличие всех эндпоинтов, схемы `bearerAuth`, доступность UI и `/v3/api-docs` без токена;
- сидер демо-данных.

## Структура проекта

```text
online-bank-java/
├── pom.xml
├── README.md
└── src/
    ├── main/
    │   ├── java/com/hackbank/
    │   │   ├── HackBankApplication.java
    │   │   ├── config/        # OpenApiConfig, DataInitializer
    │   │   ├── controller/    # Auth, Account, Transfer, Admin, Health
    │   │   ├── domain/        # User, Account, AccountTransaction, enums
    │   │   ├── dto/           # request/response records (Java records + validation)
    │   │   ├── exception/     # ApiException, ApiError, GlobalExceptionHandler
    │   │   ├── repository/    # Spring Data JPA + AccountPreview projection
    │   │   ├── security/      # JwtService, JwtAuthenticationFilter, SecurityConfig
    │   │   └── service/       # AuthService, AccountService, TransferService, AdminService, Money
    │   └── resources/application.yml
    └── test/
        ├── java/com/hackbank/ # интеграционные тесты и тесты конкурентности
        └── resources/application-test.yml
```

## Ключевые технические решения

- **Деньги — только `BigDecimal`**, `DECIMAL(19, 2)` в БД, масштаб 2; `Money` отклоняет суммы с более чем 2 знаками вместо округления.
- **История — журнал проводок по счёту**: одна строка `transactions` на счёт. Перевод создаёт две строки с общим `operationId`, что упрощает пагинацию и фильтрацию по счёту. Поля `balanceAfter` и `counterpartyAccountNumber` дают самодостаточный «чек» без джойнов.
- **Атомарность и блокировки**: `TransferService.transfer` и `AccountService.topUp` выполняются в `@Transactional`; счета блокируются `PESSIMISTIC_WRITE` (`SELECT ... FOR UPDATE`) в порядке возрастания `id`. Предварительная проверка источника и получателя использует проекции (`AccountPreview` / `List<UUID>`), чтобы не держать в persistence context устаревшие `Account`-сущности до блокирующего запроса. Дополнительно на `Account` стоит `@Version` (optimistic lock).
- **JWT stateless**: фильтр не полагается только на claims — на каждом запросе пользователь загружается из БД, поэтому блокировка и роль всегда актуальны. CSRF отключён, сессии не создаются, CORS открыт для удобства фронтенда на хакатоне.
- **Пароли**: `BCryptPasswordEncoder`, в API и логах пароли/хеши не возвращаются. Сам регистрация всегда создаёт `USER`.
- **Единая обработка ошибок** через `@RestControllerAdvice` и JSON `ApiError` с машинным `code`, сообщением, путём и `fieldErrors`.
- **OpenAPI** генерируется Springdoc, у операций есть summary/description и коды ответов; глобальная схема `bearerAuth` позволяет нажать Authorize в Swagger UI и выполнять защищённые запросы.

## Ограничения демо и что можно добавить дальше

- H2 и файловая БД — для демо; для продакшена нужны PostgreSQL/MySQL (драйвер + миграции Flyway/Liquibase), внешний секрет JWT, HTTPS, ограничение CORS.
- Нет refresh-токенов, отзыва токенов по списку, rate limiting и идемпотентности переводов (`Idempotency-Key`) — для MVP хакатона не требовались.
- Нет фронтенда/мобильного приложения, реальных платежей, 2FA/SMS, карт, кредитов и вкладов — согласно ТЗ.
- Курсы валют и кросс-валютные переводы не реализованы: переводы допускаются только между счетами в одной валюте.
- Один счёт можно пополнять без ограничений в рамках лимита `DECIMAL(19, 2)`; лимиты и лимиты операций не настраивались.
