# 🧪 Hbs-auto-tests

> Автотесты Hotel Booking System

---

## 📌 Описание

Автотесты сгруппированы по сервисам. Модули проверяют API Hotel и Booking, маршрутизацию и регистрацию сервиса.

---

## 📘 Документация по процессам

- ### [GitHub Flow](docs/github_flow.md)

---

## 🛠️ Стек технологий

- ☕ Java 21
- 🌱 Spring Boot и RestClient
- 🧪 JUnit Jupiter и AssertJ
- 🐘 Gradle с Kotlin DSL

---

## 🚀 Локальный запуск

1. Установить JDK 21 и настроить отдельные тестовые базы PostgreSQL по инструкциям [Hotel Service](https://github.com/Dikov-Hotel-Booking-System/hbs-hotel-service#-локальный-запуск) и [Booking Service](https://github.com/Dikov-Hotel-Booking-System/hbs-booking-service#-локальный-запуск).
2. В PowerShell из корня `hbs-auto-tests` подготовить тестовые ключи JWT в `config/hotel/`.

   ```powershell
   .\gradlew.bat :hotel-service:prepareHotelTestKeys
   ```

3. Из корня `hbs-eureka-server` запустить Eureka в отдельном окне PowerShell.

   ```powershell
   .\gradlew.bat bootRun --args="--server.address=127.0.0.1 --server.port=18761 --eureka.server.response-cache-update-interval-ms=1000"
   ```

4. Из корня `hbs-hotel-service` запустить Hotel с публичным тестовым ключом в отдельном окне PowerShell.

   ```powershell
   $env:HBS_INTERSERVICE_PASSWORD = "<тестовый_межсервисный_пароль>"
   $env:SPRING_SECURITY_OAUTH2_RESOURCESERVER_JWT_PUBLIC_KEY_LOCATION = "file:../hbs-auto-tests/config/hotel/jwt-public.pem"
   .\gradlew.bat bootRun --args="--server.address=127.0.0.1 --server.port=18083 --eureka.client.enabled=true --eureka.client.service-url.defaultZone=http://127.0.0.1:18761/eureka/ --eureka.instance.hostname=127.0.0.1"
   ```

5. Из корня `hbs-booking-service` запустить Booking с тем же публичным тестовым ключом в отдельном окне PowerShell.

   ```powershell
   $env:HBS_INTERSERVICE_PASSWORD = "<тестовый_межсервисный_пароль>"
   $env:SPRING_SECURITY_OAUTH2_RESOURCESERVER_JWT_PUBLIC_KEY_LOCATION = "file:../hbs-auto-tests/config/hotel/jwt-public.pem"
   .\gradlew.bat bootRun --args="--server.address=127.0.0.1 --server.port=18084 --eureka.client.enabled=true --eureka.client.service-url.defaultZone=http://127.0.0.1:18761/eureka/ --eureka.instance.hostname=127.0.0.1"
   ```

6. После миграций загрузить тестовые данные из корня `hbs-auto-tests` в PowerShell. Подставить имя тестового контейнера и параметры тестовых баз.

   ```powershell
   Get-Content -Raw .\hotel-service\fixtures\room_reservations.sql | docker exec -i <имя_контейнера_PostgreSQL> psql -U <имя_пользователя> -d <имя_тестовой_БД_Hotel> -v ON_ERROR_STOP=1
   Get-Content -Raw .\booking-service\fixtures\booking_history.sql | docker exec -i <имя_контейнера_PostgreSQL> psql -U <имя_пользователя> -d <имя_тестовой_БД_Booking> -v ON_ERROR_STOP=1
   ```

7. Из корня `hbs-api-gateway` запустить Gateway в отдельном окне PowerShell.

   ```powershell
   .\gradlew.bat bootRun --args="--server.address=127.0.0.1 --server.port=18080 --eureka.client.service-url.defaultZone=http://127.0.0.1:18761/eureka/ --eureka.client.registry-fetch-interval-seconds=1"
   ```

8. Из корня `hbs-auto-tests` запустить автотесты в отдельном окне PowerShell. Для всех трёх окон указать одинаковый случайный тестовый пароль.

   ```powershell
   $env:HBS_INTERSERVICE_PASSWORD = "<тестовый_межсервисный_пароль>"
   .\gradlew.bat test
   ```

---

## 🔗 Полезные ссылки

| Ссылка | Примечание |
|--------|------------|
| [Репозиторий](https://github.com/Dikov-Hotel-Booking-System/hbs-auto-tests) | Исходный код автотестов |
| [GitHub Actions](https://github.com/Dikov-Hotel-Booking-System/hbs-auto-tests/actions) | Запуски CI |
