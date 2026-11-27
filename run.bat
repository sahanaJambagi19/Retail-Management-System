@echo off
REM Starts the Retail Management app on Windows (needs JDK 17+, Maven and a running MySQL with db\schema.sql loaded).
REM Configuration comes from the .env file in this folder (copy .env.example to .env and edit it first).
if not exist ".env" (
  echo .env not found. Copy .env.example to .env and set DB_PASSWORD, JWT_SECRET and the BOOTSTRAP_ADMIN_* values.
  exit /b 1
)
call mvn spring-boot:run
