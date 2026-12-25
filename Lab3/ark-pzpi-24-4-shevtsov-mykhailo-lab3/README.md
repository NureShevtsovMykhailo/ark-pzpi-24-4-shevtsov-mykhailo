

# MoodTrace: лабораторна робота №3

Бізнес-логіка та функції адміністрування серверної частини.

Запуск: `docker compose up -d`, далі `mvn spring-boot:run`.
Тести: `mvn test`. Демонстрація: `scripts/lab3-demo.ps1`. Swagger: `/swagger-ui.html`.

HTTPS (необов'язково): `scripts/generate-dev-cert.ps1`, потім
`mvn spring-boot:run -Dspring-boot.run.profiles=https`.

Ключ шифрування копій задається змінною `BACKUP_KEY`; без того самого ключа копію не відновити.
Адміністратор: реєстрація з адресою `admin@moodtrace.local`.
