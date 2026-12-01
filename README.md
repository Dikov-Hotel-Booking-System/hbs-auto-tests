# 🧪 Hbs-auto-tests

> Автотесты Hotel Booking System

---

## 📌 Описание

Автотесты сгруппированы по сервисам. Модули `hotel-service`, `api-gateway` и `eureka-server` проверяют API Hotel, маршрутизацию и регистрацию сервиса. Модуль `booking-service` предназначен для проверок Booking Service.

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

1. Установить JDK 21 и настроить PostgreSQL по инструкции [Hotel Service](https://github.com/Dikov-Hotel-Booking-System/hbs-hotel-service#-локальный-запуск).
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
   $env:SPRING_SECURITY_OAUTH2_RESOURCESERVER_JWT_PUBLIC_KEY_LOCATION = "file:../hbs-auto-tests/config/hotel/jwt-public.pem"
   .\gradlew.bat bootRun --args="--server.address=127.0.0.1 --server.port=18083 --eureka.client.enabled=true --eureka.client.service-url.defaultZone=http://127.0.0.1:18761/eureka/ --eureka.instance.hostname=127.0.0.1"
   ```

5. Из корня `hbs-api-gateway` запустить Gateway в отдельном окне PowerShell.

   ```powershell
   .\gradlew.bat bootRun --args="--server.address=127.0.0.1 --server.port=18080 --eureka.client.service-url.defaultZone=http://127.0.0.1:18761/eureka/ --eureka.client.registry-fetch-interval-seconds=1"
   ```

6. Из корня `hbs-auto-tests` запустить автотесты в отдельном окне PowerShell.

   ```powershell
   .\gradlew.bat test
   ```

---

## 🔗 Полезные ссылки

| Ссылка | Примечание |
|--------|------------|
| [Репозиторий](https://github.com/Dikov-Hotel-Booking-System/hbs-auto-tests) | Исходный код автотестов |
| [GitHub Actions](https://github.com/Dikov-Hotel-Booking-System/hbs-auto-tests/actions) | Запуски CI |
