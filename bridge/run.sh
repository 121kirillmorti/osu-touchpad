#!/usr/bin/env bash
# Запуск ПК-моста на Linux / macOS
set -euo pipefail
cd "$(dirname "$0")"

PY=${PYTHON:-python3}

if ! command -v "$PY" >/dev/null 2>&1; then
  echo "Не найден python3. Установи Python 3.10+." >&2
  exit 1
fi

if ! "$PY" -c "import aiohttp, pynput" >/dev/null 2>&1; then
  echo "Первый запуск: ставлю зависимости…"
  "$PY" -m pip install --upgrade pip >/dev/null 2>&1 || true
  "$PY" -m pip install -r requirements.txt || "$PY" -m pip install --break-system-packages -r requirements.txt
fi

if [ -n "${WAYLAND_DISPLAY:-}" ] || [ "${XDG_SESSION_TYPE:-}" = "wayland" ]; then
  if ! "$PY" -c "import evdev" >/dev/null 2>&1; then
    echo "Wayland: нет python-evdev — мост будет нажимать через pynput/XWayland."
    echo "        Для нативного ввода запусти:  ./linux-setup.sh"
  fi
fi

exec "$PY" bridge.py "$@"
