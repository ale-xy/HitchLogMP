# Настройка Firebase / Google Cloud проекта

Повторяемая настройка двух проектов:

| Окружение | Проект | Ветка | Параметры |
|---|---|---|---|
| prod | `hitchlogmp` | `master` | `env/prod.conf` |
| dev | `hitchlogmp-dev` | `develop` | `env/dev.conf` |

Скрипт `setup.sh` (bash, работает с bash 3.2 из macOS; нужны `gcloud`, `firebase`, `jq`, `curl`)
проверяет проект и при `--apply` доводит его до описанного в `env/*.conf` состояния.
Заменяет ручную инструкцию задачи 1.1.

## Запуск

```bash
gcloud auth login          # gcloud-аккаунт с ролью Owner в проекте и доступом к платёжному аккаунту
firebase login

# Только чтение: отчёт OK / MISSING / DIFFERS / ERROR по каждому пункту
scripts/firebase-setup/setup.sh --env prod --check

# Создать / исправить. Перед каждым разделом спрашивает подтверждение
BILLING_ACCOUNT_ID=XXXXXX-XXXXXX-XXXXXX scripts/firebase-setup/setup.sh --env dev --apply

# Только отдельные разделы
scripts/firebase-setup/setup.sh --env dev --apply --only apis,pubsub

# Первый организатор
ORGANIZER_UID=<uid из Firebase Auth> scripts/firebase-setup/setup.sh --env dev --apply --only organizer
```

Опции: `--check` (по умолчанию), `--apply`, `--yes` (не спрашивать), `--only a,b`, `--adc`
(взять Application Default Credentials вместо `gcloud auth login` — например, в CI с сервисным аккаунтом).

Код выхода: `0` — всё OK, `1` — есть MISSING/DIFFERS, `2` — часть проверок не выполнилась (ERROR).

Повторный `--apply` ничего не меняет: каждый раздел сначала проверяется, и действие выполняется только
при MISSING/DIFFERS. Скрипт ничего не удаляет: лишние сайты, домены и ключи только показываются (INFO).

### Что не хранится в репозитории

- `BILLING_ACCOUNT_ID` — ID платёжного аккаунта. Это не секрет в строгом смысле, но идентификатор
  личного финансового аккаунта, поэтому он передаётся переменной окружения. Нужен только для привязки
  биллинга (`--apply --only billing`). Для бюджета скрипт берёт аккаунт, к которому уже привязан проект.
  В отчёте ID маскируется.
- `ORGANIZER_UID` — uid первого организатора (личные данные). Без него раздел `organizer` пропускается.
- API-ключи: скрипт их не читает и не выводит (только имя, ID ключа и ограничения).

## Разделы

| Раздел | Проверка | `--apply` |
|---|---|---|
| `project` | проект существует и ACTIVE | `gcloud projects create` |
| `firebase` | к проекту подключён Firebase | `firebase projects:addfirebase` |
| `billing` | биллинг включён (Blaze) | `gcloud billing projects link` (нужен `BILLING_ACCOUNT_ID`) |
| `apis` | включены API из списка ниже | `gcloud services enable` |
| `pubsub` | топик `billing-alerts`, у `billing-budget-alert@system.gserviceaccount.com` есть `roles/pubsub.publisher` | создать топик, выдать роль |
| `budget` | бюджет на проект (prod ₪20, dev ₪5), пороги 20/50/100%, публикация в `billing-alerts` | `gcloud billing budgets create/update` |
| `killswitch` | `functions/.env.<project>` совпадает с env-файлом (регион, топик, имя бюджета); сервисный аккаунт `billing-kill-switch@` и его роли на проект `roles/billing.projectManager`, `roles/browser` | создать аккаунт, выдать роли (файл `.env` — вручную) |
| `artifacts` | у репозитория образов функций `gcf-artifacts` (`FUNCTIONS_REGION`) есть политика очистки: удалять старше `ARTIFACT_CLEANUP_DAYS` (1 день). До первого деплоя функций репозитория нет — MANUAL | `firebase functions:artifacts:setpolicy --days 1` |
| `invoker` | аккаунт `KILL_SWITCH_SA` может вызывать сервис Cloud Run функции `billingkillswitch` (`roles/run.invoker`): от его имени Eventarc доставляет сообщения бюджета, без роли — 403. До первого деплоя функций сервиса нет — MANUAL | `gcloud run services add-iam-policy-binding billingkillswitch --role=roles/run.invoker` |
| `ci` | деплой из GitHub Actions без ключей (Workload Identity Federation): аккаунт `CI_SA` (`github-deploy@`) с ролями `CI_ROLES`, право действовать от имени аккаунтов `CI_ACT_AS` (`roles/iam.serviceAccountUser`), пул `github` с OIDC-провайдером, который пускает только репозиторий `CI_REPO_ID` и ветки `CI_BRANCHES` (dev — `develop`, prod — `master`), `roles/iam.workloadIdentityUser` для репозитория. В INFO — значения переменных `GCP_WIF_PROVIDER` / `GCP_SERVICE_ACCOUNT` для environment в GitHub | создать аккаунт, выдать роли, создать пул и провайдер, обновить условие провайдера |
| `firestore` | база `(default)`, Native, `eur3` | `gcloud firestore databases create` |
| `rules` | опубликованные правила Firestore совпадают с `firestore.rules` | `firebase deploy --only firestore:rules` |
| `storage` | бакет `<project>.firebasestorage.app` в `us-central1` | Firebase Storage API `defaultBucket` (если не сработает — вручную) |
| `hosting` | сайты Hosting из `HOSTING_SITES` | `firebase hosting:sites:create` |
| `webapp` | зарегистрировано веб-приложение Firebase | `firebase apps:create WEB` |
| `auth` | провайдеры anonymous + email/password, авторизованные домены | Identity Toolkit `config` PATCH (домены только добавляются) |
| `apikey` | веб-ключ и его HTTP referrers; список всех ключей с ограничениями, WARN для неограниченных | только проверка |
| `organizer` | `roles/{ORGANIZER_UID}.organizer == true` | запись документа через Firestore REST |

Местоположения Firestore и Storage после создания не меняются: при расхождении скрипт сообщает DIFFERS и
ничего не делает.

### Список API и зачем они

| API | Зачем |
|---|---|
| `serviceusage`, `cloudresourcemanager` | управление проектом и API (сам скрипт) |
| `firebase` | Firebase Management: приложения, `addFirebase` |
| `cloudbilling` | привязка биллинга; «рубильник» (1.7) отвязывает биллинг через этот API |
| `billingbudgets` | бюджет и оповещения |
| `pubsub` | топик `billing-alerts`, в который публикует бюджет и который слушает «рубильник» |
| `firestore`, `firebaserules` | база и деплой правил |
| `identitytoolkit`, `securetoken` | Firebase Auth (вход, обновление токенов) |
| `firebasehosting` | сайты Hosting |
| `storage`, `firebasestorage` | Cloud Storage и привязка бакета к Firebase (правила Storage) |
| `apikeys` | проверка ограничений API-ключей |
| `cloudfunctions`, `run`, `cloudbuild`, `artifactregistry` | Cloud Functions 2-го поколения: функции работают на Cloud Run, собираются Cloud Build, образы лежат в Artifact Registry |
| `eventarc` | триггеры функций 2-го поколения, в том числе Pub/Sub-триггер «рубильника» |
| `cloudscheduler` | функция по расписанию `publishChronicles` |
| `iam` | сервисный аккаунт «рубильника» (раздел `killswitch`) |

Функции — в `functions/` (задача 1.7, см. `functions/README.md`). Включение API бесплатно.

## Что делается вручную

1. **Вход через Google и Apple** (`AUTH_IDPS` в env-файле; скрипт только проверяет).
   В prod включены оба: Google — в Android/iOS-приложении (OAuth-клиент `869765129540-5pmu…`
   прописан в `composeApp/.../app/Initializer.kt`), Apple — для iOS. В dev включён только Google:
   он нужен веб-консоли (кнопка «Войти через Google», `signInWithPopup`). В веб-версии приложения
   кнопки Google нет (`isGoogleAuthUiSupported() = false` в `Platform.js.kt`).
   Включить: Firebase Console → Authentication → Sign-in method → Add new provider → Google
   (Firebase сам создаст OAuth-клиент и consent screen; указать support email). Debug-сборка
   Android, которая ходит в dev, берёт dev-клиент `383298487304-9gmi…` (`composeApp/build.gradle.kts`,
   `GOOGLE_SERVER_CLIENT_ID`).
2. **Инициализация Authentication**, если раздел `auth` сообщает «Firebase Auth is not initialized»:
   Firebase Console → Authentication → Get started. Затем `--apply --only auth`.
3. **Регистрация приложений Android и iOS** и SHA-отпечатков Android (debug и release keystore —
   release SHA-1 указан в `CLAUDE.md`): Firebase Console → Project settings → Your apps. Скачать
   `google-services.json` / `GoogleService-Info.plist` (в git не кладутся).
   Dev (2026-12-11): Android-приложение `org.gmautostop.hitchlogmp.debug`
   (`1:383298487304:android:ed6b4920a171a153633dbd`) с SHA-1/SHA-256 debug keystore
   (`~/.android/debug.keystore`; у каждого разработчика свой — добавить:
   `firebase apps:android:sha:create <appId> <sha> --project hitchlogmp-dev`). Его конфиг кладётся в
   `composeApp/src/debug/google-services.json`:
   `mkdir -p composeApp/src/debug && firebase apps:sdkconfig ANDROID 1:383298487304:android:ed6b4920a171a153633dbd --project hitchlogmp-dev -o composeApp/src/debug/google-services.json`
   (папку CLI сам не создаёт: без `mkdir` — «An unexpected error has occurred»).
   С ним debug-сборки ходят в dev (название «GMA Hitchlog (dev)»), без него — в prod, как раньше.
4. **API-ключи.** Firebase создаёт ключи автоматически при регистрации приложений. Вручную в
   Console → APIs & Services → Credentials:
   - веб-ключ (`Browser key (auto created by Firebase)`): Application restrictions → HTTP referrers,
     список из `WEB_API_KEY_REFERRERS`; API restrictions — Identity Toolkit, Token Service, Firestore,
     Firebase Installations (по необходимости);
   - Android-ключ: Android apps (package `org.gmautostop.hitchlogmp`, у debug-сборки
     `org.gmautostop.hitchlogmp.debug`, + SHA-1);
   - iOS-ключ: iOS apps (bundle id `org.gmautostop.hitchlogmp.HitchLogMP`).
   Ключи кладутся в `local.properties` / GitHub Secrets, в git — никогда.
   Аудит prod (1.9, 2026-12-11): ключей три — веб, Android, iOS, все ограничены. Два неиспользуемых
   ключа без ограничений («Android key» и «GMA Hitchlog», созданы Firebase в мае 2026, 0 обращений за
   30 дней) удалены; восстановить в течение 30 дней — `gcloud services api-keys undelete <uid>`.
   Какой ключ реально используется: `gcloud services api-keys lookup <keyString>` и метрика
   `serviceruntime.googleapis.com/api/request_count` по `credential_id` (Monitoring).
5. **Платёжный аккаунт.** Привязку делает `--apply --only billing`, но Google может потребовать
   подтверждение в консоли (Billing → Account management) или права Billing Account User.
   Бюджет создаётся в валюте платёжного аккаунта (ILS); почтовые оповещения получают администраторы
   платёжного аккаунта.
6. **Storage**, если `--apply --only storage` не смог создать бакет: Firebase Console → Storage →
   Get started, регион `us-central1`.
7. **Первый деплой функций** (`firebase deploy --only functions --project <project>`, см.
   `functions/README.md`), затем `--apply --only artifacts,invoker`: политика очистки образов
   (1 день) и право `billing-kill-switch@` вызывать функцию.
8. **GitHub Actions** (после `--apply --only ci`): в Settings → Environments репозитория environment
   `dev` (Deployment branches: только `develop`) и `prod` (только `master`), в каждом переменные
   `GCP_WIF_PROVIDER` и `GCP_SERVICE_ACCOUNT` из INFO раздела `ci`. Секреты `FIREBASE_WEB_API_KEY` и
   `FIREBASE_GCM_SENDER_ID`: у `dev` — свои (ключи dev-проекта), `prod` берёт секреты репозитория.
   Через `gh`: `gh api -X PUT repos/<repo>/environments/dev ...`, `gh variable set ... --env dev`,
   `gh secret set ... --env dev`.

## Сайты Hosting: где живут после разнесения

Имена сайтов глобально уникальны, а удалённое имя **нельзя занять снова никому**, в том числе
в другом проекте. Поэтому `hitchlog-dev` и `gma-gonki-dev`, созданные в prod-проекте, перенести в
dev-проект нельзя.

| Вариант | Плюсы | Минусы |
|---|---|---|
| А. Оставить dev-сайты в prod-проекте, собирать на них dev-конфиг | Адреса не меняются | Деплой dev требует прав в prod; dev-окружение зависит от prod-проекта |
| Б. Удалить dev-сайты в prod и создать с теми же именами в dev | — | Невозможно: имя после удаления не освобождается. Адреса будут потеряны |
| **В. Новые сайты в dev-проекте** (`hitchlog-test`, `gma-gonki-test`) | Полная изоляция: dev деплоится только в dev-проект | Новые адреса |

**Выбрано В.** Старые `hitchlog-dev` и `gma-gonki-dev` не удалены (имя не освободилось бы): с задачи
1.8 на них выложен только редирект на `hitchlog-test.web.app` / `gma-gonki-test.web.app`, CI их не
трогает, в `.firebaserc` их больше нет.
