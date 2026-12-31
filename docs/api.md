# API сервера

Актуально для версии `v1.6.0`.

Базовый адрес: `https://your-domain.example`

## Авторизация

- `POST /auth/register` - зарегистрировать пользователя.
- `POST /auth/login` - войти в аккаунт.
- `POST /auth/refresh` - получить новую пару токенов без повторного ввода пароля.

Обычная регистрация доступна только после завершения мастера `/setup` и только если администратор разрешил регистрацию.

Отключенный администратором пользователь не может войти и не может использовать ранее выданный token.

Тело запроса:

```json
{
  "email": "user@example.com",
  "password": "secret123"
}
```

Ответ:

```json
{
  "access_token": "...",
  "refresh_token": "...",
  "token_type": "bearer"
}
```

`access_token` действует 30 дней по умолчанию. Android хранит оба токена в защищённом хранилище и при ответе `401` один раз обновляет сессию через `/auth/refresh`, затем повторяет исходный запрос. Активная сессия может продлеваться без ограничения, пока refresh-токен регулярно обновляется. Один refresh-токен действует 180 дней по умолчанию.

Тело запроса `/auth/refresh`:

```json
{
  "refresh_token": "..."
}
```

Старые access-токены без признака типа продолжают приниматься до окончания собственного срока. Refresh-токен нельзя использовать в заголовке `Authorization` вместо access-токена.

## Синхронизация

Для `PATCH` и `DELETE /items/{item_id}` можно передать `X-Base-Updated-At` со значением `updated_at` из последнего ответа. Сервер проверяет версию под блокировкой строки. Если товар изменился, ответ будет `409` без записи. Повтор уже применённой операции с тем же идентификатором по-прежнему возвращает сохранённый результат. Без заголовка сохраняется поведение старых клиентов.

- `GET /sync/events` (2.3.0, PostgreSQL) — поток SSE с Bearer-авторизацией. Событие `data: sync` при подключении и после изменений означает, что нужно запросить дельту. Данные товаров не передаются. Комментарий каждые 15 секунд поддерживает соединение. Через 15 минут клиент переподключается с проверкой авторизации. При 404/405 продолжайте обычную синхронизацию.
- В PostgreSQL версии списков теперь основаны на счётчиках ревизий. Не разбирайте строки версий на клиенте: сравнивайте на равенство. При обновлении сервера первый запрос может вернуть все списки.

- `GET /sync` - получить списки пользователя и товары.
- `POST /sync/delta` (с 2.2.0) - получить изменения. Авторизация и заголовки клиента те же, что для `GET /sync`. Тело первого запроса: `{}`, следующих: объект `versions` из предыдущего ответа, например `{"42":"<версия>"}`.

Ответ содержит `order` (все доступные ID в порядке отображения), `versions` (ID → непрозрачная версия) и `lists` (только новые и изменённые списки целиком). При сборке замените изменившиеся записи по ID и оставьте только ID из `order`. Пустой `lists` не означает, что списков больше нет. После потери снимка повторите запрос с `{}`. Android хранит снимок отдельно от локальных правок в памяти процесса. При 404/405 клиент переходит на `GET /sync`.

Заголовок:

```text
Authorization: Bearer <token>
```

Архивные списки в `/sync` не возвращаются.

При `/sync` Android-клиент может передать сведения о версии приложения. Сервер сохраняет последние значения у пользователя и показывает их в `/admin/users`.

```text
X-Client-App: shopping-list-android
X-Client-Version: 1.6.0
X-Client-Version-Code: 38
X-Client-Platform: android
X-Client-Os-Version: 14
```

Старые клиенты без этих заголовков продолжают работать.

## Идемпотентность offline-операций

Новые Android-клиенты отправляют UUID `client_operation_id` для операций offline queue. Его можно передать в теле `POST /lists` и `POST /lists/{list_id}/items`, а также в заголовке:

```text
X-Client-Operation-Id: <uuid>
```

Если сервер уже применил операцию с таким `client_operation_id` для текущего пользователя, повторный запрос возвращает сохраненный результат и не выполняет действие второй раз.

Старые клиенты без `client_operation_id` работают как раньше.

## Списки

- `POST /lists` - создать список.
- `PATCH /lists/{list_id}` - переименовать список, доступно владельцу.
- `DELETE /lists/{list_id}` - удалить список; для участника без владения удаляет только его доступ.
- `POST /lists/{list_id}/copy` - создать копию списка.
- `GET /lists/{list_id}/members` - посмотреть участников списка.
- `POST /lists/{list_id}/share` - открыть доступ пользователю по email.
- `POST /lists/{list_id}/invite` - создать одноразовую invite-ссылку.
- `POST /invites/{token}/accept` - принять invite-ссылку.
- `GET /join/{token}` - HTML-страница invite-ссылки для открытия Android-приложения.

Срок действия приглашений задается переменной `INVITE_TOKEN_HOURS`, по умолчанию 168 часов.

## Товары

- `POST /lists/{list_id}/items` - добавить товар.
- `PATCH /items/{item_id}` - изменить название, количество или отметку покупки.
- `DELETE /items/{item_id}` - удалить товар.
- `DELETE /lists/{list_id}/items` - очистить список.
- `DELETE /lists/{list_id}/items/checked` - удалить купленные товары.
- `PATCH /lists/{list_id}/items/checked` - вернуть купленные товары в блок "Купить".

## История

- `GET /lists/{list_id}/activity` - последние события списка.
- `DELETE /lists/{list_id}/activity` - очистить историю выбранного списка.
- `DELETE /admin/activity` - очистить всю историю действий, только admin.

## Публичная конфигурация

- `GET /server-config`

Ответ не содержит секретов, паролей, JWT-ключей и строки подключения к БД.

```json
{
  "app_name": "Список покупок",
  "external_url": "https://shopping.example.com",
  "allow_registration": true,
  "setup_completed": true
}
```

## Health endpoints

- `GET /health` - старый endpoint для обратной совместимости.
- `GET /health/live` - процесс API жив; глубокую проверку БД не делает.
- `GET /health/ready` - API готов обслуживать запросы; проверяет БД и состояние миграций.
- `GET /health/db` - безопасная проверка БД без раскрытия строки подключения.

Android-экран диагностики использует `/health/live`, `/health/ready` и `/server-config`, чтобы показать доступность сервера, версию backend и публичную конфигурацию. Эти запросы не требуют токен и не раскрывают секреты.

Пример:

```json
{
  "status": "ok",
  "version": "1.6.0",
  "timestamp": "2026-06-13T12:00:00"
}
```

## Metrics

- `GET /metrics`

JSON endpoint с безопасными счетчиками:

- `users_total`
- `lists_total`
- `items_total`
- `invites_active`
- `client_operations_total`
- `app_uptime_seconds`
- `db_status`
- `version`

Endpoint не возвращает email пользователей, пароли, токены и секреты.

## Admin endpoints

Все admin endpoints требуют Bearer token администратора.

### Состояние

- `GET /admin`
- `GET /admin/status`
- `GET /admin/system`
- `GET /admin/logs`
- `GET /admin/diagnostics`

`/admin/system` показывает версию backend, статус БД, текущую и ожидаемую Alembic revision, uptime, режим регистрации, время запуска и время сервера. Секреты не выводятся.

### Пользователи

- `GET /admin/users`
- `POST /admin/users/{user_id}/disable`
- `POST /admin/users/{user_id}/enable`
- `POST /admin/users/{user_id}/set-password`

Нельзя отключить последнего активного администратора. `password_hash` не показывается.

`GET /admin/users` поддерживает параметры:

- `query` - поиск по email;
- `status` - `all`, `active`, `disabled`, `admins`;
- `sort` - `created_at`, `email`, `last_sync`, `android_version`.

Тело `set-password`:

```json
{
  "password": "new-secret-password"
}
```

### Списки

- `GET /admin/lists`
- `GET /admin/lists/{list_id}`
- `POST /admin/lists/{list_id}/archive`
- `POST /admin/lists/{list_id}/restore`

Hard delete через admin API в этом релизе не добавлен. Безопасный вариант для эксплуатации - archive/restore.

`GET /admin/lists` поддерживает параметры:

- `query` - поиск по названию списка;
- `status` - `all`, `active`, `archived`.

### Приглашения

- `GET /admin/invites`
- `POST /admin/invites/{invite_id}/revoke`

Raw token полностью не показывается. Отозванное приглашение нельзя принять.

`GET /admin/invites` поддерживает параметры:

- `query` - поиск по названию списка или ID списка;
- `status` - `active`, `used`, `expired`, `revoked`, `all`.

## Защита веб-форм

HTML-форма `/setup` использует CSRF token и проверку `Origin`/`Referer`. Мобильный API с Bearer token CSRF token не требует.

Rate limit хранится в памяти процесса и сбрасывается при перезапуске контейнера.

## Android-клиент

- Минимальная версия Android: Android 8.0 Oreo.
- Минимальный API: 26.
- Целевая версия сборки: Android 15, API 35.
