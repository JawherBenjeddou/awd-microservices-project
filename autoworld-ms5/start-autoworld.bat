@echo off
cd /d "%~dp0"
echo === AutoWorld MS5 ===
docker info >/dev/null 2>&1
if errorlevel 1 (
  echo Docker Desktop n est pas demarre. Lancez-le puis relancez ce script.
  pause
  exit /b 1
)
echo Construction et demarrage des conteneurs...
echo Les telechargements deja termines sont conserves : en cas d echec reseau, relancez simplement ce script.
docker compose up -d --build
if errorlevel 1 (
  echo.
  echo ECHEC du build. Relancez start-autoworld.bat : il reprendra ou il s est arrete.
  pause
  exit /b 1
)
echo.
docker compose ps
echo.
echo Patientez 1 a 2 minutes que les services Spring s enregistrent dans Eureka, puis :
echo Application : http://localhost:4200   (client1/client1, pro1/pro1, admin1/admin1)
echo Eureka      : http://localhost:8761
echo Swagger MS5 : http://localhost:8085/swagger-ui.html
pause
