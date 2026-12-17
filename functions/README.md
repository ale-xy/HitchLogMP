# Cloud Functions

TypeScript, firebase-functions v2 (2-е поколение, Cloud Run), Node.js 24. Зачем функции и какие —
`docs/RACE_SERVICE_ARCHITECTURE.md` §5.0.

| Функция | Триггер | Что делает |
|---|---|---|
| `billingKillSwitch` | Pub/Sub, топик бюджета (`BILLING_TOPIC`, `billing-alerts`) | При фактических тратах ≥ 100% бюджета отвязывает биллинг от проекта |
| `publishChronicles` | Расписание, в начале каждого часа UTC | Публикует хроники гонок, у которых истёк срок для последнего экипажа |

## Структура

```
src/index.ts                         регистрация функций, параметры
src/killSwitch/notification.ts       разбор уведомления бюджета
src/killSwitch/decision.ts           чистая логика: конфиг и решение «отключать / нет»
src/killSwitch/handler.ts            обработка сообщения: решение → Billing API (через интерфейс)
src/killSwitch/billingClient.ts      интерфейс BillingClient и реальный клиент (Cloud Billing REST)
src/killSwitch/emulatorBillingClient.ts  фейк для эмулятора (состояние в Firestore-эмуляторе)
src/publishChronicles.ts             выборка гонок, публикация и перепубликация одной хроники
src/chroniclePublicationDeadline.ts срок публикации по легенде и составу экипажей
src/publishedChronicleSnapshot.ts    отбор полей публичного снимка
test/unit/                           юнит-тесты (vitest), Billing API — фейк
test/emulator/                       тест на эмуляторе (functions + pubsub + firestore)
.env.<projectId>                     параметры функций для проекта (без секретов, в git)
```

## Команды

```bash
cd functions
npm install
npm run lint            # eslint + проверка типов (src и тесты)
npm run build           # tsc → lib/
npm test                # юнит-тесты
npm run test:emulator   # сборка + эмуляторы functions, pubsub, firestore (проект demo-hitchlogmp) + тест
npm run serve           # эмуляторы для ручной проверки
```

Эмулятору нужен Java 21+ (как и тестам правил). `test:emulator` работает в demo-проекте: в Google
ничего не уходит. Тест публикует в Pub/Sub-эмулятор фейковые уведомления бюджета (ниже порога,
прогноз, чужой бюджет, мусор, 100%, повтор) и проверяет решение функции. В эмуляторе Billing API не
вызывается никогда: вместо него `EmulatorBillingClient` хранит «биллинг» в документе
`_emulatorBilling/{project}` Firestore-эмулятора и пишет итог каждого сообщения в
`_emulatorBilling/{project}/outcomes/{messageId}`.

## Параметры

Параметры (`defineString`) берутся из `.env.<projectId>`: `.env.hitchlogmp` (prod),
`.env.hitchlogmp-dev` (dev), `.env.demo-hitchlogmp` (эмулятор). Перечислены все параметры: если
какого-то нет, Firebase CLI спросит его при деплое и допишет в файл.

| Параметр | Значение | Что |
|---|---|---|
| `FUNCTIONS_REGION` | `europe-west1` | регион всех функций (рядом с Firestore `eur3`) |
| `BILLING_TOPIC` | `billing-alerts` | топик, в который публикует бюджет |
| `KILL_SWITCH_BUDGET_NAME` | prod `hitchlog`, dev `hitchlogmp-dev monthly` | реагировать только на этот бюджет |
| `KILL_SWITCH_BUDGET_ID` | пусто | ID бюджета, проверяется вместе с именем. Задан в dev и prod; узнать: `gcloud billing budgets list --billing-account=… --billing-project=<проект>` |
| `KILL_SWITCH_THRESHOLD` | `1.0` | доля бюджета, при которой биллинг отключается |
| `KILL_SWITCH_MAX_EVENT_AGE_HOURS` | `24` | более старые сообщения игнорируются |
| `KILL_SWITCH_DRY_RUN` | `false` | `true` — только писать решение в лог |

`FUNCTIONS_REGION`, `BILLING_TOPIC` и `KILL_SWITCH_BUDGET_NAME` должны совпадать с
`scripts/firebase-setup/env/*.conf` (`FUNCTIONS_REGION`, `BILLING_TOPIC`, `BUDGET_DISPLAY_NAME`) —
это проверяет раздел `killswitch` скрипта `setup.sh`.

## «Рубильник»: как решает

Бюджет шлёт сообщение в топик несколько раз в день, независимо от порогов. Функция:

1. Неверный конфиг → ничего не делает, пишет ошибку (ложное отключение prod хуже перерасхода ₪20).
2. Не JSON / нет `costAmount`, `budgetAmount`, `budgetDisplayName` → игнорирует.
3. Другой бюджет (имя или ID не совпадают) → игнорирует. В топик проекта публикует только его бюджет,
   но если кто-то добавит бюджет на весь платёжный аккаунт с тем же топиком, он не отключит проект.
4. Сообщение старше 24 ч → игнорирует (повторная доставка, очередь после долгого простоя).
5. Считает только фактические траты: `costAmount / budgetAmount ≥ KILL_SWITCH_THRESHOLD` (1.0).
   Прогноз (`forecastThresholdExceeded`) и пороги 20/50% не отключают.
6. Превышение → читает `billingInfo` проекта. Уже отвязан → ничего (идемпотентно). Не удалось прочитать
   → считает, что включён. `DRY_RUN` → только лог. Иначе `PUT projects/{id}/billingInfo`
   с `billingAccountName: ""`.
7. Ошибка отключения → лог ERROR и исключение. Повторов Pub/Sub нет (`retry: false`): следующее
   уведомление бюджета придёт в течение нескольких часов и попытка повторится.

ID платёжного аккаунта в логах маскируется (первые 2 и последние 4 символа, как `mask()` в `setup.sh`).

После отключения проект работает в ограничениях Spark: функции и Storage перестают работать до ручной
привязки биллинга (Firestore, Auth и Hosting — в бесплатных квотах).

**Вернуть биллинг:**
```bash
gcloud billing projects link <PROJECT_ID> --billing-account=<BILLING_ACCOUNT_ID>
```
или Console → Billing → My projects → Change billing. Нужна роль Billing Account User на платёжном
аккаунте и Project Billing Manager / Owner на проекте. Перед этим разобраться, откуда траты.

## Права

`billingKillSwitch` работает от своего сервисного аккаунта `billing-kill-switch@<project>.iam.gserviceaccount.com`
(в коде `serviceAccount: "billing-kill-switch@"`). Его создаёт `setup.sh --apply --only killswitch`
и выдаёт роли на проект:

- `roles/billing.projectManager` (Project Billing Manager) — отвязать биллинг
  (`resourcemanager.projects.deleteBillingAssignment`);
- `roles/browser` — прочитать `billingInfo` проекта (`resourcemanager.projects.get`).

Пример Google выдаёт функции Billing Account Administrator на весь платёжный аккаунт — это шире,
чем нужно: для отвязки одного проекта хватает роли на проекте. Привязать биллинг обратно этот аккаунт
не может (для этого нужна роль на платёжном аккаунте) — и не должен.

Для `publishChronicles` нужен отдельный аккаунт `publish-chronicles@<project-id>.iam.gserviceaccount.com`
с `roles/datastore.user`. Перед первой выкладкой в каждый проект создайте аккаунт и выдайте ему роль:

```bash
gcloud iam service-accounts create publish-chronicles --project "$PROJECT_ID"
gcloud projects add-iam-policy-binding "$PROJECT_ID" \
  --member="serviceAccount:publish-chronicles@$PROJECT_ID.iam.gserviceaccount.com" \
  --role="roles/datastore.user"
```

У выкладывающего должна быть роль `roles/iam.serviceAccountUser` на этом аккаунте, а также права
на настройку Cloud Scheduler и установку `roles/run.invoker` на сервисе. Firebase CLI использует
аккаунт функции для OIDC-вызова по расписанию. Для CI добавьте `publish-chronicles` в `CI_ACT_AS`
и проверьте права CI на Scheduler и Cloud Run. Подготовка Cloud Tasks описана в [инструкции к деплою](../docs/DEPLOYMENT.md#cloud-tasks).

## Публикация хроник

Изменения гонки и экипажей запускают пересчёт срока. При горизонте до 30 дней функция
ставит задачу `publishRaceChroniclesTask` в регионе FUNCTIONS_REGION. Если срок изменился,
новый ID заменяет старый. Проверки ID и срока в транзакции защищают от устаревших вызовов.
Часовой запуск постранично проверяет гонки в статусах `PUBLISHED` и `CLOSED`, в том числе
будущие старты. При сбое очереди наступившие сроки обрабатываются напрямую.
До завершения всех снимков каталог остаётся закрытым. Срок блокировки правок
`chroniclesEffectiveAt` не зависит от задержки доставки задачи.
Срок равен времени старта плюс весь рест и максимальное округлённое вверх `КВП / коэффициент`
среди экипажей в текущем списке участников. Коэффициенты для мужских, смешанных и женских двоек
соответственно 0,9, 1 и 1,05. Для одиночных гонок действует КВП из легенды. Если состав в парной
или командной гонке пуст либо неполон, автоматический срок по легенде не рассчитывается.
Доверенный серверный срок можно задать вручную в 3.7. Если автоматический срок известен,
ручной срок может только отложить публикацию.

Повторный запуск после сбоя создаёт новое поколение снимков. Перед его открытием функция
повторно проверяет срок и состав экипажей. При изменении состава публикация будет повторена при
следующем запуске. Правила открывают отдельный снимок по ID экипажа после записи
`chroniclesPublishedAt`, если публичная страница включена и поколение совпадает. Имена берутся
из опубликованного списка экипажей. Экипаж без живого лога получает снимок после появления
исходных данных и вызова перепубликации.

Если записи синхронизировались после публикации, вызов `republishChronicle` обновляет только
снимок выбранного экипажа. Консоль вызывает `chroniclePublication` с действиями `get`, `schedule`
или `republish`. Обработчик проверяет роль арбитра в гонке и повторяет проверку перед
транзакционной записью. Ручной срок не может предшествовать расчётному.

Публичный список доступен по документу `races/{raceId}/publicChronicleDirectory/current` и
содержит ID экипажей текущего поколения. Часовое расписание заполняет каталог при публикации
и для гонок с уже опубликованными снимками.

## Деплой

Сначала: `setup.sh --env <env> --check` — разделы `apis` и `killswitch` должны быть OK
(при необходимости `--apply --only apis,killswitch`).

```bash
firebase deploy --only functions --project hitchlogmp-dev   # dev
firebase deploy --only functions --project hitchlogmp       # prod
```

`predeploy` в `firebase.json` запускает `lint` и `build`.

Первый деплой в проект:
- Может упасть с 403 «Validation failed for trigger … serviceusage.services.use»: служебные аккаунты
  Pub/Sub и Eventarc создаются этим же деплоем, права расходятся несколько минут. Повторить через 2–3 минуты.
- Без политики очистки образов CLI в интерактивном режиме спросит её, а с `--non-interactive`
  задеплоит функции и завершится с ошибкой. Политика ставится отдельно:
  `setup.sh --env <env> --apply --only artifacts` (это `firebase functions:artifacts:setpolicy --days 1`).
- Eventarc вызывает функцию от имени `billing-kill-switch@`, а Firebase CLI выдаёт `roles/run.invoker`
  только стандартному аккаунту. Без этой роли каждое сообщение бюджета получает 403 и до функции
  не доходит (в логах Cloud Run: «The request was not authenticated»). После деплоя:
  `setup.sh --env <env> --apply --only invoker`.

Проверка в dev без отключения: временно `KILL_SWITCH_DRY_RUN=true` в `.env.hitchlogmp-dev`, деплой,
публикация тестового сообщения в топик, лог `DRY RUN — would disable billing`. «Боевой» тест
(реальная отвязка) — только в dev, никогда в prod.

## Доступ к хронике

`chronicleSharing` — callable HTTPS-функция. Владелец хроники выбирает режим, добавляет зрителя по действующему коду или отзывает доступ. Для гоночной хроники владелец должен состоять в экипаже. Зритель получает только активные записи и минимальные поля для просмотра. Перед каждой выдачей сервер заново проверяет режим, право доступа и окончание гонки. Для открытия ссылки вход не нужен. Функция использует существующий сервисный аккаунт публикации `publish-chronicles`.

В режиме `USERS` владелец вызывает `findViewer` с `logId` и `code`. Ответ `{uid, displayName, canEdit}` показывает текущие права. Поиск не меняет доступ. После подтверждения `addViewer` получает `logId`, `code`, `viewerUid` и `canEdit`. Функция повторно проверяет код в транзакции и отклоняет запрос, если код теперь принадлежит другому человеку. Без `viewerUid` разрешено выдать только просмотр. Редактирование доступно только для личной хроники с меткой времени создания. Поле `canEdit` возвращается для каждого зрителя в настройках, для элементов `list` и в ответе `summary`.

В `chronicleShares/{logId}` функция одновременно обновляет `viewers`, `viewerUids` и `editorUids`. При смене режима с `USERS` списки очищаются. Функция сверяет владельца, время создания, гонку, экипаж и `scope.sharingResetAt` с данными хроники. При привязке к гонке клиент записывает серверное время в `logs/{logId}.sharingResetAt`, чтобы после отвязки старые права не восстановились. Отсутствующая метка равнозначна `null`. При несовпадении данных доступ сразу закрывается, а при следующем запросе настроек владелец получает режим `PRIVATE` и функция удаляет устаревшие настройки и ссылку.
