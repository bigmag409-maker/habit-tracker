# API трекера

Сайт и API доступны через Gateway на `http://localhost:8080`. Для запросов к привычкам нужен заголовок `X-Profile-Id` со значением `id` из ответа сервиса профилей.

| Метод | Путь | Результат |
| --- | --- | --- |
| GET | `/health` | Состояние Gateway |
| GET | `/habits` | Демонстрационные данные ранней практики Docker |
| POST | `/api/profiles` | Новый профиль с именем `name` |
| GET | `/api/profiles/{id}` | Профиль по идентификатору |
| GET | `/api/habits?week=ГГГГ-ММ-ДД` | Привычки, отметки выбранной недели и лучшая серия за всё время. `week` — дата понедельника |
| POST | `/api/habits` | Новая привычка с `title` и необязательным `color` |
| PUT | `/api/habits/{id}/check-ins/{date}` | Поставить отметку |
| DELETE | `/api/habits/{id}/check-ins/{date}` | Снять отметку |

Допустимые цвета — `green`, `purple`, `orange`, `blue`. Если неделя пропущена, API берёт текущую. Двойной PUT на одну дату сохраняет одну отметку. Для будущей даты API возвращает `400`. Поле `bestStreak` показывает наибольшее число последовательных дней с отметками за всё время. POST `/api/events` доступен в сети Compose и используется сервисом Habits.

## Пример через curl

Команды для Bash, в том числе Git Bash в VS Code. Сначала подставьте `id` из ответа создания профиля. Затем подставьте `id` из ответа создания привычки. Для `DAY` используйте дату, которая уже наступила по московскому времени.

```bash
BASE=http://localhost:8080
curl -i "$BASE/health"
curl -i "$BASE/api/profiles" -H 'Content-Type: application/json' --data '{"name":"Демо"}'
PROFILE='id-из-ответа'

curl -i "$BASE/api/habits" -H "X-Profile-Id: $PROFILE" \
  -H 'Content-Type: application/json' --data '{"title":"Читать 20 минут","color":"green"}'
HABIT='id-из-ответа'
DAY=$(TZ=Europe/Moscow date +%F)

curl -i -X PUT "$BASE/api/habits/$HABIT/check-ins/$DAY" -H "X-Profile-Id: $PROFILE"
curl -i "$BASE/api/habits" -H "X-Profile-Id: $PROFILE"
docker compose logs --tail 15 activity
```

Создание профиля и привычки возвращает `201`, отметка и список — `200`. В ответе списка дата появляется в массиве `completedDates`. После пересоздания контейнеров с тем же томом повторный GET возвращает ту же дату.
