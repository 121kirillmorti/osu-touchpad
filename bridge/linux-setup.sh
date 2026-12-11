#!/usr/bin/env bash
# Настройка Linux для osu! touchpad.
# Нужна в основном для Wayland: мост будет нажимать клавиши через /dev/uinput.
set -euo pipefail
cd "$(dirname "$0")"

PY=${PYTHON:-python3}

echo "== osu! touchpad: настройка Linux =="
echo

if ! command -v "$PY" >/dev/null 2>&1; then
  echo "Не найден python3. Установи: sudo pacman -S python  (или apt install python3)" >&2
  exit 1
fi

echo "[1/3] Python-зависимости"
"$PY" -m pip install --user -r requirements.txt || "$PY" -m pip install --break-system-packages -r requirements.txt

SESSION="${XDG_SESSION_TYPE:-}"
if [ -n "${WAYLAND_DISPLAY:-}" ] || [ "$SESSION" = "wayland" ]; then
  echo
  echo "[2/3] Wayland: ставлю python-evdev"
  "$PY" -m pip install --user evdev || "$PY" -m pip install --break-system-packages evdev || true
else
  echo
  echo "[2/3] X11/Windows-подобная сессия: evdev не обязателен"
fi

echo
echo "[3/3] Доступ к /dev/uinput"
if [ -w /dev/uinput ] 2>/dev/null; then
  echo "  уже есть доступ — отлично"
else
  echo "  выдаю доступ группе input (потребуется sudo)"
  echo 'KERNEL=="uinput", MODE="0660", GROUP="input", OPTIONS+="static_node=uinput"' \
    | sudo tee /etc/udev/rules.d/99-uinput-osu.rules >/dev/null
  sudo modprobe uinput 2>/dev/null || true
  sudo udevadm control --reload-rules 2>/dev/null || true
  sudo udevadm trigger 2>/dev/null || true
  sudo usermod -aG input "$USER" || true
  echo
  echo "  Готово. Если группа добавилась впервые — перелогинься (или reboot)."
  echo "  Быстрая проверка:  ls -l /dev/uinput"
fi

echo
echo "Всё. Запуск:  ./run.sh"
