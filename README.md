# 🧪 Hbs-auto-tests

> Автотесты Hotel Booking System

---

## 📌 Описание

Автотесты сгруппированы по сервисам. Модуль `hotel-service` проверяет HTTP API Hotel Service. Модуль `booking-service` предназначен для проверок Booking Service.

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

3. В PowerShell из корня соседнего проекта `hbs-hotel-service` запустить Hotel с публичным тестовым ключом.

   ```powershell
   $env:SERVER_PORT = "18083"
   $env:EUREKA_CLIENT_ENABLED = "false"
   $env:SPRING_SECURITY_OAUTH2_RESOURCESERVER_JWT_PUBLIC_KEY_LOCATION = "file:../hbs-auto-tests/config/hotel/jwt-public.pem"
   .\gradlew.bat bootRun
   ```

4. В отдельном окне PowerShell из корня `hbs-auto-tests` запустить автотесты.

   ```powershell
   .\gradlew.bat :hotel-service:test
   ```

---

## 🔗 Полезные ссылки

| Ссылка | Примечание |
|--------|------------|
| [Репозиторий](https://github.com/Dikov-Hotel-Booking-System/hbs-auto-tests) | Исходный код автотестов |
| [GitHub Actions](https://github.com/Dikov-Hotel-Booking-System/hbs-auto-tests/actions) | Запуски CI |
