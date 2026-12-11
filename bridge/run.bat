@echo off
chcp 65001 >nul
title osu! touchpad - bridge
cd /d "%~dp0"

set "PY=python"
where python >nul 2>nul
if errorlevel 1 (
  where py >nul 2>nul
  if errorlevel 1 (
    echo.
    echo [x] Python не найден. Установи с https://python.org
    echo     Важно: галочка "Add python.exe to PATH" при установке.
    echo.
    pause
    exit /b 1
  )
  set "PY=py -3"
)

net session >nul 2>&1
if errorlevel 1 (
  echo [i] Запуск без прав администратора.
  echo     Если osu! у тебя запущен от админа, закрой окно и запусти run.bat
  echo     через "Запуск от имени администратора", иначе Windows не пропустит ввод.
  echo.
)

%PY% -c "import aiohttp, pynput" >nul 2>nul
if errorlevel 1 (
  echo [*] Первый запуск: ставлю зависимости...
  %PY% -m pip install --upgrade pip >nul
  %PY% -m pip install -r requirements.txt
  if errorlevel 1 (
    echo.
    echo [x] Не получилось поставить зависимости. Проверь интернет и права.
    pause
    exit /b 1
  )
)

echo [i] Если Windows спросит про доступ к сети — разреши для частных сетей.
echo.

%PY% bridge.py %*
echo.
pause
