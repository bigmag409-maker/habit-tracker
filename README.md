# Трекер привычек

Трекер помогает вести список ежедневных привычек, отмечать выполнение и видеть прогресс за неделю. Для каждой привычки видна лучшая серия подряд. Этот сайт продолжает [таблицу привычек](habits.md) и [план API](api-plan.md) из первых практик.

## Запуск

В PowerShell из корня репозитория. Нужен запущенный Docker Desktop или Docker Engine с Compose.

```powershell
if (!(Test-Path db-password.txt)) {
    [IO.File]::WriteAllText((Join-Path $PWD 'db-password.txt'), [guid]::NewGuid().ToString('N'))
}
docker compose up --build -d --wait
docker compose ps
```

Откройте [http://localhost:8080](http://localhost:8080/). Если порт занят, задайте `$env:WEB_PORT = '8086'` перед запуском. На компьютере, где проект проверялся в WSL, он доступен на порту 8086, заданном в локальном `.env`. В этом окружении команды Docker можно вызывать через `wsl -d HabitTrackerDocker -- docker compose ps`.

Нажмите **Новая привычка**, введите имя профиля и название, затем отметьте выполнение. Повторный клик снимает отметку. Кнопки над таблицей переключают недели. Лучшая серия считается за всё время по последовательным дням с отметками. Браузер запоминает идентификатор учебного профиля.

```powershell
docker compose logs --tail 20 habits activity
docker compose stop
```

Пароль БД читается из Compose secret. Файл `db-password.txt` исключён из Git. Внутренние API и порт PostgreSQL доступны в сети Compose, а сайт публикуется для локального браузера. Команда `docker compose down` оставляет данные в томе `db_data`.

## Сервисы

| Сервис | Что делает |
|---|---|
| `gateway` | Отдаёт сайт и направляет HTTP-запросы к профилям и привычкам |
| `profiles` | Создаёт и читает профили |
| `habits` | Записывает привычки и отметки в PostgreSQL, считает лучшую серию |
| `activity` | Принимает события о создании привычки и изменении отметок, пишет их в журнал |
| `db` | PostgreSQL из образа `postgres:16`, база `habits` и том `db_data` |

Перед созданием привычки Habits проверяет профиль по HTTP. После записи он отправляет событие в Activity. Profiles и Habits работают с одной PostgreSQL через JDBC. У каждого Java-сервиса свой двухэтапный Dockerfile. Maven собирает приложение, затем образ Java запускает собранный JAR. Сайт использует HTML, CSS и JavaScript.

Три уровня C4 представлены в [редактируемой схеме diagrams.net](docs/architecture.drawio) и [экспорте PNG](docs/architecture.png).

## Проверка и материалы для защиты

[Проверочные кейсы](docs/cases.md) · [Маршруты и команды curl](api.md) · [Результаты запуска и скриншоты](docs/verification.md)

Сценарий на curl проверяет обычные запросы, граничные случаи, журнал Activity и сохранение данных.

```powershell
./docs/check-api.ps1 -Recreate
```

## Этапы по лекциям

| Тег | Практика |
|---|---|
| `lecture-1` | Git и GitHub, [граф веток](git-network.png) и [разрешение конфликта](git-conflict.md) |
| `lecture-2-docker` | Java API в отдельном Docker-контейнере, [скриншоты и вывод команд](evidence/) |
| `lecture-4-compose` | Java-контейнер и PostgreSQL, [скриншоты и вывод Compose](evidence-compose/) |
| `lecture-5-c4` | Диаграммы Context, Container и Component |
| `v1.0.0` | Сайт, Gateway, три микросервиса, PostgreSQL и проверочные сценарии |

Файлы ранней практики Compose доступны в [labs/lecture-4](labs/lecture-4/). Прежний `GET /habits` возвращает исходный демонстрационный список. Сайт использует `/api/habits` и сохраняет отметки профиля в PostgreSQL.
