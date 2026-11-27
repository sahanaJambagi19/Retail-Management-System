@echo off
REM Creates retail_db, the retail_user account and all tables from db\schema.sql using a local MySQL 8.
REM Usage: setup-db.bat <root-password> <retail_user-password>   (the 2nd value must equal DB_PASSWORD in .env)
if "%~2"=="" ( echo Usage: setup-db.bat ROOT_PASSWORD RETAIL_USER_PASSWORD & exit /b 1 )
mysql -u root -p%1 < db\schema.sql || exit /b 1
mysql -u root -p%1 -e "CREATE USER IF NOT EXISTS 'retail_user'@'localhost' IDENTIFIED BY '%2'; GRANT ALL ON retail_db.* TO 'retail_user'@'localhost'; FLUSH PRIVILEGES;"
echo Database ready.
