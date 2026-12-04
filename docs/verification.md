# Проверка запуска и API

Ниже вывод запуска и проверок из текущего репозитория. Система проверена в Docker Engine с Compose на Windows через WSL. Gateway был доступен на локальном порту 8086.

## Сборка

Фрагмент вывода `docker compose up --build -d --wait`.

```text
Image habit-tracker-original-activity Built
Image habit-tracker-original-profiles Built
Image habit-tracker-original-habits Built
Image habit-tracker-original-gateway Built
```

## Проверочные сценарии curl

В выводе видны состояния контейнеров, HTTP-ответы, события Activity и повторное чтение данных после пересоздания контейнеров. Профили и привычки здесь созданы для проверки.

```text
NAME                                IMAGE                             COMMAND                  SERVICE    CREATED              STATUS                        PORTS
habit-tracker-original-activity-1   habit-tracker-original-activity   "java -jar app.jar"      activity   About a minute ago   Up About a minute (healthy)   8083/tcp
habit-tracker-original-db-1         postgres:16                       "docker-entrypoint.s…"   db         About a minute ago   Up About a minute (healthy)   5432/tcp
habit-tracker-original-gateway-1    habit-tracker-original-gateway    "java -jar app.jar"      gateway    About a minute ago   Up About a minute (healthy)   127.0.0.1:8086->8080/tcp
habit-tracker-original-habits-1     habit-tracker-original-habits     "java -jar app.jar"      habits     About a minute ago   Up About a minute (healthy)   8082/tcp
habit-tracker-original-profiles-1   habit-tracker-original-profiles   "java -jar app.jar"      profiles   About a minute ago   Up About a minute (healthy)   8081/tcp
GET /health -> HTTP 200
{"status":"ok","service":"gateway"}
GET /habits -> HTTP 200
[{"id":1,"name":"Пить воду","streak":3},{"id":2,"name":"Зарядка","streak":5},{"id":3,"name":"Чтение 20 минут","streak":2}]
POST /api/profiles -> HTTP 201
{"id":"0afa249a-a936-4135-8a2b-b76de0d01bad","name":"Проверка API"}
GET /api/profiles/0afa249a-a936-4135-8a2b-b76de0d01bad -> HTTP 200
{"id":"0afa249a-a936-4135-8a2b-b76de0d01bad","name":"Проверка API"}
POST /api/habits -> HTTP 400
{"error":"Название должно содержать от 1 до 80 символов"}
POST /api/habits -> HTTP 201
{"id":"aad80525-72b4-465d-b132-d4b13609bb17","title":"Читать 20 минут","color":"green","bestStreak":0,"completedDates":[]}
PUT /api/habits/aad80525-72b4-465d-b132-d4b13609bb17/check-ins/2026-12-05 -> HTTP 400
{"error":"Нельзя поставить отметку на будущую дату"}
POST /api/profiles -> HTTP 201
{"id":"83d324fb-796c-44ce-9a60-fde8c496592b","name":"Второй профиль"}
PUT /api/habits/aad80525-72b4-465d-b132-d4b13609bb17/check-ins/2026-12-04 -> HTTP 404
{"error":"Привычка не найдена"}
PUT /api/habits/aad80525-72b4-465d-b132-d4b13609bb17/check-ins/2026-12-04 -> HTTP 200
{"completed":true,"habitId":"aad80525-72b4-465d-b132-d4b13609bb17","date":"2026-12-04"}
PUT /api/habits/aad80525-72b4-465d-b132-d4b13609bb17/check-ins/2026-12-04 -> HTTP 200
{"completed":true,"habitId":"aad80525-72b4-465d-b132-d4b13609bb17","date":"2026-12-04"}
GET /api/habits?week=2026-11-30 -> HTTP 200
[{"id":"aad80525-72b4-465d-b132-d4b13609bb17","title":"Читать 20 минут","color":"green","bestStreak":1,"completedDates":["2026-12-04"]}]
PUT /api/habits/aad80525-72b4-465d-b132-d4b13609bb17/check-ins/2026-12-03 -> HTTP 200
{"completed":true,"habitId":"aad80525-72b4-465d-b132-d4b13609bb17","date":"2026-12-03"}
GET /api/habits?week=2026-11-30 -> HTTP 200
[{"id":"aad80525-72b4-465d-b132-d4b13609bb17","title":"Читать 20 минут","color":"green","bestStreak":2,"completedDates":["2026-12-03","2026-12-04"]}]
OK: two consecutive dates form a two-day streak
DELETE /api/habits/aad80525-72b4-465d-b132-d4b13609bb17/check-ins/2026-12-04 -> HTTP 200
{"completed":false,"habitId":"aad80525-72b4-465d-b132-d4b13609bb17","date":"2026-12-04"}
GET /api/habits?week=2026-11-30 -> HTTP 200
[{"id":"aad80525-72b4-465d-b132-d4b13609bb17","title":"Читать 20 минут","color":"green","bestStreak":1,"completedDates":["2026-12-03"]}]
PUT /api/habits/aad80525-72b4-465d-b132-d4b13609bb17/check-ins/2026-12-04 -> HTTP 200
{"completed":true,"habitId":"aad80525-72b4-465d-b132-d4b13609bb17","date":"2026-12-04"}
activity-1  | event action=created habit=aad80525-72b4-465d-b132-d4b13609bb17
activity-1  | event action=checked habit=aad80525-72b4-465d-b132-d4b13609bb17 date=2026-12-04
activity-1  | event action=checked habit=aad80525-72b4-465d-b132-d4b13609bb17 date=2026-12-03
activity-1  | event action=unchecked habit=aad80525-72b4-465d-b132-d4b13609bb17 date=2026-12-04
activity-1  | event action=checked habit=aad80525-72b4-465d-b132-d4b13609bb17 date=2026-12-04
docker compose down (keep named volume)
docker compose up -d --wait
NAME                                IMAGE                             COMMAND                  SERVICE    CREATED          STATUS                    PORTS
habit-tracker-original-activity-1   habit-tracker-original-activity   "java -jar app.jar"      activity   22 seconds ago   Up 21 seconds (healthy)   8083/tcp
habit-tracker-original-db-1         postgres:16                       "docker-entrypoint.s…"   db         22 seconds ago   Up 21 seconds (healthy)   5432/tcp
habit-tracker-original-gateway-1    habit-tracker-original-gateway    "java -jar app.jar"      gateway    22 seconds ago   Up 5 seconds (healthy)    127.0.0.1:8086->8080/tcp
habit-tracker-original-habits-1     habit-tracker-original-habits     "java -jar app.jar"      habits     22 seconds ago   Up 10 seconds (healthy)   8082/tcp
habit-tracker-original-profiles-1   habit-tracker-original-profiles   "java -jar app.jar"      profiles   22 seconds ago   Up 15 seconds (healthy)   8081/tcp
GET /api/habits?week=2026-11-30 -> HTTP 200
[{"id":"aad80525-72b4-465d-b132-d4b13609bb17","title":"Читать 20 минут","color":"green","bestStreak":2,"completedDates":["2026-12-03","2026-12-04"]}]
OK: habit, completed date, and streak persisted
OK: API cases passed
```

## Сайт

В Microsoft Edge проверены создание привычек, добавление и снятие отметок, двухдневная серия, переключение недели, повторная загрузка страницы и отображение при ширине 390 px.

![Работающий сайт с демонстрационными привычками и лучшими сериями](site.png)
