# Kitchen • развёртывание обновления

Клонируйте репозитории autentigo, rajtigo и recepto в три соседних каталога. Для сборки нужны все три каталога. Общая конфигурация находится в recepto/stack. Команды для сервера рассчитаны на Linux с systemd, Docker Engine, Compose v2.39.4, Nginx и Certbot. Примеры предполагают размещение каталогов в /opt/kitchen. Выполняйте административные команды на своём сервере от root.

## 1. Перед обновлением

- Если уже работают базы, сохраните данные, старые версии приложений и настройки. Скрипт backup.sh рассчитан на общий стек с именем kitchen. Для старого стека его можно скопировать в старый каталог stack и запустить перед обновлением.
- Сохраните имя проекта и тома. Не применяйте down -v. Liquibase добавит версию сессии и таблицу кодов. При возврате старой версии кода помните, что она не проверяет новую версию сессии.
- Обновите клиент вместе с сервером. Старые refresh-токены больше не принимаются. Существующие учётные записи сохранены без повторного подтверждения почты. Старые тестовые записи из Mailpit следует разобрать до публичного запуска. Если в локальных томах были только тестовые данные, лучше использовать отдельный чистый сервер.

## 2. Почта и запуск

Выберите SMTP-провайдера с STARTTLS на порту 587. Подтвердите адрес отправителя у провайдера и выполните его инструкции по SPF и DKIM. Для порта 465 с неявным TLS эта конфигурация не предназначена.

~~~sh
cd /opt/kitchen/recepto/stack
umask 077
cp -n .env.example .env
chmod 600 .env
~~~

В .env укажите SMTP_HOST, SMTP_PORT, SMTP_USERNAME, SMTP_PASSWORD и SMTP_FROM_ADDRESS. Используйте отдельный пароль приложения или SMTP-ключ. Для значений с символом доллара используйте одинарные кавычки Compose. Не отправляйте файл в чат или Git. Пользователи с доступом к Docker могут прочитать переменные контейнера.

~~~sh
docker compose config -q
docker compose up --build -d --wait
docker compose ps
systemctl enable --now docker
~~~

Если остался старый контейнер Mailpit, проверьте его имя через docker ps и остановите только этот контейнер. Новый стек не использует его и не открывает 8025. Проверяйте доставку на собственном действующем ящике, включая папку «Спам». При ошибке SMTP проверьте журнал autentigo и панель провайдера. Успешный ответ на запрос кода не гарантирует доставку.

Три API и три БД используют restart unless-stopped. Явно остановленные контейнеры сами не вернутся. Для проверки после перезапуска сервера выполните docker compose ps, проверьте healthy у шести сервисов. Одноразовый init должен завершиться с кодом 0. Отдельные compose.yaml в корнях репозиториев для этой инструкции не используются.

## 3. Изменения для клиента

Публичный адрес ниже условный. При локальном доступе замените https://api.example.com/auth на http://127.0.0.1:8080. Для rights и recipes используйте 8081 и 8082.

1. POST /auth/v1/users:requestRegistrationCode с JSON {"email":"you@example.com"}.
2. Получите шестизначный код на указанный адрес. POST /auth/v1/users с JSON {"email":"you@example.com","password":"ваш длинный пароль","code":"012345"}. Код передаётся строкой. Без подтверждения запись не создаётся.
3. POST /auth/v1/sessions с JSON {"basic":{"email":"you@example.com","password":"ваш длинный пароль"}}.
4. Передавайте access_token в Authorization Bearer. Примеры маршрутов — GET /recipes/v1/feed и POST /rights/v1/roles. Административные права назначаются через CLI из README recepto.
5. Для сброса пароля используйте POST /auth/v1/users:requestPasswordReset и POST /auth/v1/users:confirmPasswordReset. Формат этих запросов сохранён.

Новый пароль содержит 8–128 кодовых точек Unicode и не может состоять только из пробелов. Код регистрации и код сброса разделены. Срок каждого 15 минут от выдачи, максимум 5 попыток. Повторный запрос в течение 60 секунд не отправляет ещё одно письмо. Возвращайте пользователя на экран входа при отказе обновления сессии. Новые access-токены действуют 15 минут и могут оставаться действительными до истечения срока после сброса. Refresh-токены действуют до 30 дней и отзываются при сбросе.

## 4. Nginx и HTTPS

Nginx принимает HTTPS на одном домене и передаёт запросы трём сервисам на localhost. Swagger доступен локально. Публичные запросы на отправку писем ограничены по IP. Настройте DNS вашего имени на этот сервер и откройте снаружи TCP 80 и 443. API и PostgreSQL наружу не публикуйте. Убедитесь, что nginx.conf включает /etc/nginx/conf.d/*.conf внутри http и выбранное имя не занято другим сайтом.

~~~sh
cd /opt/kitchen/recepto/stack
DOMAIN=api.example.com  # замените на свой домен
mkdir -p /var/www/kitchen-acme
sed "s/api\.example\.com/$DOMAIN/g" bootstrap.conf > /etc/nginx/conf.d/kitchen.conf
nginx -t && systemctl enable --now nginx && systemctl reload nginx
certbot certonly --webroot -w /var/www/kitchen-acme --cert-name "$DOMAIN" -d "$DOMAIN"
~~~

Продолжайте после успешного выпуска сертификата. Не используйте для публичного сайта тестовый сертификат.

~~~sh
sed "s/api\.example\.com/$DOMAIN/g" kitchen.conf > /etc/nginx/conf.d/kitchen.conf
nginx -t && systemctl reload nginx
mkdir -p /etc/letsencrypt/renewal-hooks/deploy
printf '%s\n' '#!/bin/sh' 'nginx -t && systemctl reload nginx' > /etc/letsencrypt/renewal-hooks/deploy/kitchen
chmod 750 /etc/letsencrypt/renewal-hooks/deploy/kitchen
systemctl enable --now certbot.timer
certbot renew --dry-run
curl -i "https://$DOMAIN/recipes/v1/feed"
~~~

Для пакетов с другим таймером проверьте systemctl list-timers. Без токена лента должна вернуть 401. Проверьте также редирект HTTP на HTTPS и регистрацию с реальной почтой.

## 5. Резервное копирование

~~~sh
cd /opt/kitchen/recepto/stack
install -m 644 kitchen-backup.service kitchen-backup.timer /etc/systemd/system/
systemctl daemon-reload
systemctl start kitchen-backup.service
journalctl -u kitchen-backup.service -n 30
systemctl enable --now kitchen-backup.timer
systemctl list-timers kitchen-backup.timer
~~~

Ежедневно около 03:15 UTC создаётся отдельный каталог /var/backups/kitchen с тремя дампами PostgreSQL и SHA256SUMS. Каждый архив читается pg_restore перед публикацией. Незавершённый набор останется в .partial.*. Каждый дамп имеет собственный момент снимка. При необходимости согласованного снимка всех сервисов временно остановите запись. Скрипт не удаляет копии. Настройте контроль свободного места и политику хранения. Скопируйте набор на отдельное защищённое хранилище с шифрованием. Отдельно храните настройки SMTP, конфигурации и секреты. При выдаче новых ключей JWT после аварии пользователи войдут заново.

### Проверка восстановления

Проверяйте на отдельном тестовом стеке с теми же именами ролей и пустыми БД. Ниже создаются отдельные базы с суффиксом _check. При ошибке остановитесь. Команды не перезаписывают рабочие базы.

~~~sh
set -eu
cd /opt/kitchen/recepto/stack
DIR=/var/backups/kitchen/ЗАМЕНИТЕ_НА_МЕТКУ_ВРЕМЕНИ
(cd "$DIR" && sha256sum -c SHA256SUMS)
for pair in auth-db:autentigo rights-db:rajtigo recipe-db:recepto; do
  db=${pair#*:}
  svc=${pair%:*}
  docker compose exec -T "$svc" createdb -U postgres -O "$db" "${db}_check"
  docker compose exec -T "$svc" pg_restore -U postgres --exit-on-error --single-transaction -d "${db}_check" < "$DIR/$db.dump"
  docker compose exec -T "$svc" psql -U postgres -d "${db}_check" -c 'SELECT count(*) FROM databasechangelog'
done
~~~

Также сверяйте количество пользователей, ролей и рецептов с ожидаемыми значениями. До перехода на восстановленные БД проведите проверку входа и чтения данных.

## 6. Автоматическая проверка

Запустите sh test.sh из recepto/stack на машине с Docker Compose v2.39.4. Тест использует отдельный проект kitchen-test, непубличные порты, тестовые адреса и свой SMTP-приёмник. Настоящие письма не отправляются. Результат PASS означает, что все проверки regression.py прошли. Тестовые тома сохраняются. Не используйте имя kitchen-test для рабочих данных.

## Справка

[Повторный запуск контейнеров](https://docs.docker.com/engine/containers/start-containers-automatically/) · [Certbot](https://eff-certbot.readthedocs.io/en/stable/using.html) · [Nginx proxy_pass](https://nginx.org/en/docs/http/ngx_http_proxy_module.html) · [PostgreSQL pg_dump](https://www.postgresql.org/docs/17/app-pgdump.html)
