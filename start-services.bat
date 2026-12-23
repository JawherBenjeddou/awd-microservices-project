@echo off
cd /d "%~dp0"

echo Verification de Docker...
docker info >nul 2>&1 || (echo Docker Desktop n est pas demarre. Ouvrez-le, attendez Engine running, puis relancez. & pause & exit /b 1)

echo Demarrage de RabbitMQ...
docker start rabbitmq >nul 2>&1 || docker run -d --name rabbitmq --restart unless-stopped -p 5672:5672 -p 15672:15672 rabbitmq:management
timeout /t 25 /nobreak >nul

echo MySQL doit etre demarre dans XAMPP ou WAMP.
set SPRING_PROFILES_ACTIVE=
set PAYMENTS_SERVICE_URL=
set AUTOWORLD_AGENCY_INCIDENT_THRESHOLD=
set AUTOWORLD_MESSAGING_ENABLED=

set "LOGGING_FILE_NAME=%~dp0logs\eureka.log"
start "Eureka 8761" /d "%~dp0eureka-server" cmd /k mvnw.cmd spring-boot:run
timeout /t 25 /nobreak >nul

set "LOGGING_FILE_NAME=%~dp0logs\ms5.log"
start "MS5 8085" /d "%~dp0MS5-Gestion-Agences" cmd /k ..\vehicle-rental-service\mvnw.cmd clean spring-boot:run

set "LOGGING_FILE_NAME=%~dp0logs\ms2.log"
start "MS2 8082" /d "%~dp0vehicle-rental-service" cmd /k mvnw.cmd spring-boot:run

set "LOGGING_FILE_NAME=%~dp0logs\gateway.log"
start "Gateway 8080" /d "%~dp0gateway-service" cmd /k ..\vehicle-rental-service\mvnw.cmd spring-boot:run

set LOGGING_FILE_NAME=
echo.
echo Attendez environ 90 secondes, ouvrez http://localhost:8761 puis lancez test-integration.ps1
pause
