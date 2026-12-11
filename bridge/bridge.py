#!/usr/bin/env python3
"""
osu! touchpad — мост «телефон → ПК».

Поднимает WebSocket-сервер, принимает нажатия с телефона и превращает их
в реальные нажатия клавиш (по умолчанию Z и X — дефолт в osu!lazer).

Заодно отдаёт веб-версию пульта: достаточно открыть http://<ip-пк>:8765
в браузере телефона, если не хочется ставить APK.

Запуск:
    python bridge.py
    python bridge.py --port 8765 --key-z z --key-x x
"""

from __future__ import annotations

import argparse
import asyncio
import errno
import contextlib
import json
import logging
import os
import signal
import socket
import sys
import time
from pathlib import Path

try:
    from aiohttp import WSMsgType, web
except ModuleNotFoundError:  # pragma: no cover
    sys.exit(
        "Не хватает зависимостей.\n"
        "Запусти:  pip install -r requirements.txt"
    )

VERSION = "1.3"
# В PyInstaller-сборке (--onefile) ресурсы лежат во временной папке sys._MEIPASS.
_BASE_DIR = Path(getattr(sys, "_MEIPASS", Path(__file__).resolve().parent))
WEB_DIR = _BASE_DIR / "web"

# --------------------------------------------------------------------------- #
#  ANSI / консоль
# --------------------------------------------------------------------------- #
if os.name == "nt":
    os.system("")  # включает ANSI-последовательности в Windows-консоли
    with contextlib.suppress(Exception):
        sys.stdout.reconfigure(encoding="utf-8")
        sys.stderr.reconfigure(encoding="utf-8")

RESET = "\033[0m"
BOLD = "\033[1m"
DIM = "\033[2m"
CYAN = "\033[96m"
GREEN = "\033[92m"
YELLOW = "\033[93m"
RED = "\033[91m"
MAGENTA = "\033[95m"

log = logging.getLogger("osu-pad")

# Автопоиск: приложение шлёт UDP-широковещательный запрос, мост отвечает.
DISCOVERY_PORT = 8766
DISCOVERY_MAGIC = b"OSU_TOUCHPAD_DISCOVER_V1"


def is_admin() -> bool:
    """Windows UIPI не пускает ввод обычного процесса в окно, запущенное от админа."""
    if os.name == "nt":
        try:
            import ctypes

            return bool(ctypes.windll.shell32.IsUserAnAdmin())
        except Exception:  # noqa: BLE001
            return False
    try:
        return os.geteuid() == 0
    except AttributeError:
        return False


# --------------------------------------------------------------------------- #
#  Бэкенды ввода
# --------------------------------------------------------------------------- #
class KeyboardBackend:
    name = "none"

    def press(self, key: str) -> None:  # pragma: no cover - интерфейс
        pass

    def release(self, key: str) -> None:  # pragma: no cover - интерфейс
        pass

    def close(self) -> None:
        pass


class LogBackend(KeyboardBackend):
    """Ничего не нажимает, только пишет в консоль. Для проверки связи."""

    name = "log"

    def press(self, key: str) -> None:
        log.info("нажатие  ↓ %s", key.upper())

    def release(self, key: str) -> None:
        log.debug("отпущено ↑ %s", key.upper())


class PynputBackend(KeyboardBackend):
    """Windows / macOS / Linux X11 — обычный SendInput / XTest."""

    name = "pynput"

    def __init__(self) -> None:
        from pynput.keyboard import Controller, Key

        self._controller = Controller()
        self._Key = Key

    def _resolve(self, key: str):
        special = getattr(self._Key, key, None)
        if special is not None:
            return special
        return key

    def press(self, key: str) -> None:
        self._controller.press(self._resolve(key))

    def release(self, key: str) -> None:
        self._controller.release(self._resolve(key))


class UinputBackend(KeyboardBackend):
    """Linux (в том числе Wayland) через /dev/uinput. Нужен python-evdev."""

    name = "uinput"

    _LETTERS = [chr(c) for c in range(ord("a"), ord("z") + 1)]
    _DIGITS = [str(d) for d in range(10)]
    _ALIASES = {
        "space": "KEY_SPACE",
        "enter": "KEY_ENTER",
        "return": "KEY_ENTER",
        "shift": "KEY_LEFTSHIFT",
        "lshift": "KEY_LEFTSHIFT",
        "rshift": "KEY_RIGHTSHIFT",
        "ctrl": "KEY_LEFTCTRL",
        "control": "KEY_LEFTCTRL",
        "alt": "KEY_LEFTALT",
        "tab": "KEY_TAB",
        "esc": "KEY_ESC",
        "escape": "KEY_ESC",
        "backspace": "KEY_BACKSPACE",
        "up": "KEY_UP",
        "down": "KEY_DOWN",
        "left": "KEY_LEFT",
        "right": "KEY_RIGHT",
        "minus": "KEY_MINUS",
        "equal": "KEY_EQUAL",
        "comma": "KEY_COMMA",
        "dot": "KEY_DOT",
        "slash": "KEY_SLASH",
        "semicolon": "KEY_SEMICOLON",
        "quote": "KEY_APOSTROPHE",
    }

    def __init__(self, keys: list[str] | tuple[str, ...] = ()) -> None:
        from evdev import UInput, ecodes

        self._ecodes = ecodes
        wanted = set(keys) | set(self._LETTERS) | set(self._DIGITS) | set(self._ALIASES)
        codes = sorted({self._code(key) for key in wanted})
        self._device = UInput({ecodes.EV_KEY: codes}, name="osu-touchpad")
        self._registered: set[int] = set(codes)

    def _code(self, key: str) -> int:
        name = key.lower()
        attr = self._ALIASES.get(name)
        if attr is None:
            if len(name) == 1 and name.isalpha():
                attr = "KEY_" + name.upper()
            elif len(name) == 1 and name.isdigit():
                attr = "KEY_" + name
            else:
                raise ValueError(f"неизвестная клавиша: {key!r}")
        code = getattr(self._ecodes, attr, None)
        if code is None:
            raise ValueError(f"нет кода клавиши для {key!r}")
        return code

    def _check(self, code: int) -> None:
        if code not in self._registered:
            raise ValueError(f"клавиша {code} не зарегистрирована в uinput")

    def press(self, key: str) -> None:
        code = self._code(key)
        self._check(code)
        self._device.write(self._ecodes.EV_KEY, code, 1)
        self._device.syn()

    def release(self, key: str) -> None:
        code = self._code(key)
        self._check(code)
        self._device.write(self._ecodes.EV_KEY, code, 0)
        self._device.syn()

    def close(self) -> None:
        with contextlib.suppress(Exception):
            self._device.close()


def make_keyboard(preferred: str, extra_keys: list[str]) -> KeyboardBackend:
    """Собирает рабочий бэкенд с разумным фолбэком."""
    order: list[str]
    if preferred == "auto":
        if sys.platform.startswith("linux") and (
            os.environ.get("WAYLAND_DISPLAY") or os.environ.get("XDG_SESSION_TYPE") == "wayland"
        ):
            order = ["uinput", "pynput", "log"]
        else:
            order = ["pynput", "uinput", "log"]
    else:
        order = [preferred] if preferred == "log" else [preferred, "log"]

    for name in order:
        try:
            if name == "log":
                return LogBackend()
            if name == "pynput":
                backend = PynputBackend()
            elif name == "uinput":
                backend = UinputBackend(extra_keys)
            else:
                continue
            # прогреваем нужные клавиши, чтобы ошибка вылезла сразу
            for key in extra_keys:
                backend.press(key)
                backend.release(key)
            UIColor = GREEN
            log.info("%sБэкенд ввода: %s%s", UIColor, backend.name, RESET)
            return backend
        except Exception as exc:  # noqa: BLE001 - хотим любой фолбэк
            log.warning("Бэкенд %s недоступен: %s", name, exc)
    log.warning("Ни один бэкенд не поднялся — работаю в режиме лога")
    return LogBackend()


# --------------------------------------------------------------------------- #
#  Маршрутизация клавиш
# --------------------------------------------------------------------------- #
class Router:
    """Держит состояние клавиш, чтобы не оставить «зажатую» ноту."""

    def __init__(self, keyboard: KeyboardBackend, keymap: dict[str, str]) -> None:
        self.keyboard = keyboard
        self.keymap = keymap
        self._down: dict[str, bool] = {}
        self.presses = 0
        self.last_press_at = 0.0

    def down(self, code: str) -> None:
        physical = self.keymap.get(code)
        if physical is None:
            return
        # Повторный down без up: некоторые игры не видят второй тап,
        # поэтому честно отпускаем и жмём заново.
        if self._down.get(code):
            self.keyboard.release(physical)
            self._down[code] = False
        self.keyboard.press(physical)
        self._down[code] = True
        self.presses += 1
        self.last_press_at = time.monotonic()

    def up(self, code: str) -> None:
        physical = self.keymap.get(code)
        if physical is None or not self._down.get(code):
            return
        self.keyboard.release(physical)
        self._down[code] = False

    def release_all(self) -> None:
        for code, is_down in list(self._down.items()):
            if is_down:
                self.up(code)

    def pressed_codes(self) -> list[str]:
        return [code for code, is_down in self._down.items() if is_down]


# --------------------------------------------------------------------------- #
#  HTTP / WebSocket
# --------------------------------------------------------------------------- #
def lan_addresses() -> list[str]:
    ips: set[str] = set()
    try:
        probe = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
        try:
            probe.connect(("8.8.8.8", 80))
            ips.add(probe.getsockname()[0])
        finally:
            probe.close()
    except OSError:
        pass
    with contextlib.suppress(OSError):
        for info in socket.getaddrinfo(socket.gethostname(), None, socket.AF_INET):
            ip = info[4][0]
            if not ip.startswith("127."):
                ips.add(ip)
    return sorted(ips)


class DiscoveryProtocol(asyncio.DatagramProtocol):
    """Отвечает на UDP-запрос автопоиска (порт 8766)."""

    def __init__(self, ws_port: int) -> None:
        self.ws_port = ws_port
        self.transport: asyncio.DatagramTransport | None = None

    def connection_made(self, transport: asyncio.BaseTransport) -> None:  # type: ignore[override]
        self.transport = transport  # type: ignore[assignment]

    def datagram_received(self, data: bytes, addr: tuple[str, int]) -> None:
        if data.strip() != DISCOVERY_MAGIC or self.transport is None:
            return
        payload = json.dumps(
            {
                "app": "osu-touchpad",
                "version": VERSION,
                "name": socket.gethostname(),
                "port": self.ws_port,
            }
        ).encode("utf-8")
        self.transport.sendto(payload, addr)
        log.debug("Автопоиск: ответил %s", addr[0])


class Hub:
    """Изменяемое состояние сервера (aiohttp не любит мутацию app после старта)."""

    def __init__(self, router: Router) -> None:
        self.router = router
        self.active = None  # type: ignore[assignment]
        self.started = time.time()


def make_app(router: Router, args: argparse.Namespace):
    app = web.Application()
    hub = Hub(router)
    app["hub"] = hub

    hello = {
        "type": "hello",
        "version": VERSION,
        "keys": {"left": router.keymap.get("z", "z"), "right": router.keymap.get("x", "x")},
        "labels": {"left": "Z", "right": "X"},
    }

    async def index(_request: web.Request) -> web.StreamResponse:
        response = web.FileResponse(WEB_DIR / "index.html")
        response.headers["Cache-Control"] = "no-store"
        return response

    async def info(_request: web.Request) -> web.StreamResponse:
        return web.json_response(
            {
                "app": "osu-touchpad",
                "version": VERSION,
                "presses": router.presses,
                "uptime": round(time.time() - hub.started, 1),
                "keys": hello["keys"],
                "backend": router.keyboard.name,
                "held": router.pressed_codes(),
                "name": socket.gethostname(),
                "discovery": None if args.no_discovery else args.discovery_port,
            }
        )

    async def pad_favicon(_request: web.Request) -> web.StreamResponse:
        raise web.HTTPNotFound()

    async def ws_handler(request: web.Request) -> web.WebSocketResponse:
        ws = web.WebSocketResponse(heartbeat=5.0, compress=False, max_msg_size=64)
        await ws.prepare(request)

        previous: web.WebSocketResponse | None = hub.active
        hub.active = ws
        if previous is not None and not previous.closed:
            router.release_all()
            with contextlib.suppress(Exception):
                await previous.close(code=4001, message="подключился новый пульт")

        peer = request.remote or "?"
        agent = request.headers.get("User-Agent", "?")
        log.info("%sПульт подключён%s (%s)", GREEN, RESET, peer)
        log.debug("UA: %s", agent)

        await ws.send_str(json.dumps(hello, ensure_ascii=False))

        try:
            async for message in ws:
                if message.type == WSMsgType.TEXT:
                    data = message.data
                    if not data:
                        continue
                    # пинг: "p<монотонное время>" -> отдаём обратно тем же кадром
                    if data[0] == "p":
                        await ws.send_str(data)
                        continue
                    if data == "hi":
                        await ws.send_str(json.dumps(hello, ensure_ascii=False))
                        continue
                    if data in ("z1", "x1"):
                        router.down(data[0])
                        log.debug("↓ %s", data[0].upper())
                    elif data in ("z0", "x0"):
                        router.up(data[0])
                        log.debug("↑ %s", data[0].upper())
                    elif data == "release":
                        router.release_all()
                elif message.type == WSMsgType.ERROR:
                    log.warning("Ошибка WebSocket: %s", ws.exception())
        finally:
            # Самое важное: не оставить зажатую клавишу после обрыва связи.
            router.release_all()
            if hub.active is ws:
                hub.active = None
            if not ws.closed:
                await ws.close()
            log.info("%sПульт отключён%s (%s)", YELLOW, RESET, peer)

        return ws

    app.router.add_get("/", index)
    app.router.add_get("/ws", ws_handler)
    app.router.add_get("/api/info", info)
    app.router.add_get("/favicon.ico", pad_favicon)
    if WEB_DIR.is_dir():
        app.router.add_static("/static/", WEB_DIR, show_index=False)
    return app


# --------------------------------------------------------------------------- #
#  Красивый старт
# --------------------------------------------------------------------------- #
def print_banner(args: argparse.Namespace, urls: list[str], keymap: dict[str, str]) -> None:
    line = "─" * 56
    print()
    print(f"{CYAN}{BOLD}  osu! touchpad  v{VERSION}{RESET}  {DIM}· мост телефон → ПК{RESET}")
    print(f"{DIM}{line}{RESET}")
    print(f"  клавиши:  {BOLD}{keymap['z'].upper()}{RESET} и {BOLD}{keymap['x'].upper()}{RESET}"
          f"   {DIM}(нажми в osu!lazer: Z / X по умолчанию){RESET}")
    if urls:
        print(f"  открой на телефоне {DIM}(тот же Wi-Fi){RESET}:")
        for url in urls:
            print(f"    {GREEN}{BOLD}{url}{RESET}")
    print(f"{DIM}{line}{RESET}")
    print(f"  {DIM}APK-версия подключается к этому же адресу: порт {args.port}{RESET}")
    print(f"  {DIM}USB без Wi-Fi:  adb reverse tcp:{args.port} tcp:{args.port}  →  адрес 127.0.0.1{RESET}")
    if not args.no_discovery:
        print(f"  {DIM}автопоиск: UDP {args.discovery_port} — в приложении нажми «Найти ПК»{RESET}")
    if os.name == "nt" and not is_admin():
        print(f"  {YELLOW}Windows: если osu! запущен от админа, перезапусти run.bat тоже от админа{RESET}")
    print(f"{DIM}{line}{RESET}")
    print(f"  ждём подключения телефона…  {DIM}(Ctrl+C — выход){RESET}")
    print()

    # QR-код, если установлен qrcode (необязательно)
    if urls:
        try:
            import qrcode  # type: ignore
        except ModuleNotFoundError:
            return
        with contextlib.suppress(Exception):
            qr = qrcode.QRCode(border=1)
            qr.add_data(urls[0])
            qr.make(fit=True)
            qr.print_ascii(invert=True)


async def run(args: argparse.Namespace) -> None:
    keymap = {"z": args.key_z.lower(), "x": args.key_x.lower()}
    keyboard = make_keyboard(args.backend, [keymap["z"], keymap["x"]])
    router = Router(keyboard, keymap)
    app = make_app(router, args)

    runner = web.AppRunner(app, access_log=None)
    await runner.setup()
    host = args.host

    # Если порт занят (часто остаётся висеть прошлый мост) — берём следующий свободный.
    requested_port = args.port
    port = requested_port
    last_error: OSError | None = None
    for candidate in range(requested_port, requested_port + 25):
        try:
            site = web.TCPSite(runner, host, candidate, reuse_address=True)
            await site.start()
            port = candidate
            break
        except OSError as exc:
            last_error = exc
            if exc.errno not in (errno.EADDRINUSE, errno.EACCES):
                keyboard.close()
                sys.exit(f"{RED}Не удалось занять порт {candidate}: {exc}{RESET}")
    else:
        keyboard.close()
        sys.exit(
            f"{RED}Не удалось занять ни один порт "
            f"{requested_port}–{requested_port + 24}: {last_error}{RESET}\n"
            f"Попробуй другой порт:  --port {requested_port + 100}"
        )

    args.port = port
    if port != requested_port:
        print(
            f"{YELLOW}Порт {requested_port} занят — мост взял свободный {BOLD}{port}{RESET}"
            f"{YELLOW}.{RESET}"
        )

    if host in ("0.0.0.0", "::"):
        urls = [f"http://{ip}:{port}" for ip in lan_addresses()]
    else:
        urls = [f"http://{host}:{port}"]

    loop = asyncio.get_running_loop()
    discovery_transport: asyncio.DatagramTransport | None = None
    if not args.no_discovery:
        try:
            discovery_transport, _ = await loop.create_datagram_endpoint(
                lambda: DiscoveryProtocol(args.port),
                local_addr=("0.0.0.0", args.discovery_port),
            )
        except OSError as exc:
            log.warning("Автопоиск не поднялся на UDP %s: %s", args.discovery_port, exc)
            args.no_discovery = True  # чтобы не обещать в баннере то, чего нет

    print_banner(args, urls, keymap)

    stop = asyncio.Event()

    def _stop(*_args: object) -> None:
        stop.set()

    for sig in (signal.SIGINT, signal.SIGTERM):
        with contextlib.suppress(NotImplementedError):
            loop.add_signal_handler(sig, _stop)
    if os.name == "nt":
        with contextlib.suppress(Exception):
            signal.signal(signal.SIGINT, lambda *_: _stop())

    with contextlib.suppress(asyncio.CancelledError):
        await stop.wait()

    print(f"\n{YELLOW}Выключаюсь…{RESET}")
    router.release_all()
    if discovery_transport is not None:
        discovery_transport.close()
    await runner.cleanup()
    keyboard.close()
    print(f"{DIM}Пока. Наиграл {router.presses} нажатий.{RESET}")


def build_parser() -> argparse.ArgumentParser:
    parser = argparse.ArgumentParser(
        description="Мост: телефон превращается в две клавиши для osu! (по умолчанию Z и X).",
        formatter_class=argparse.ArgumentDefaultsHelpFormatter,
    )
    parser.add_argument("--host", default="0.0.0.0", help="адрес, на котором слушать")
    parser.add_argument("--port", type=int, default=8765, help="порт моста")
    parser.add_argument("--key-z", default="z", help="клавиша для кнопки Z")
    parser.add_argument("--key-x", default="x", help="клавиша для кнопки X")
    parser.add_argument(
        "--backend",
        choices=["auto", "pynput", "uinput", "log"],
        default="auto",
        help="чем нажимать клавиши (log — проверка без нажатий)",
    )
    parser.add_argument(
        "--no-discovery",
        action="store_true",
        help="выключить автопоиск по UDP",
    )
    parser.add_argument(
        "--discovery-port",
        type=int,
        default=DISCOVERY_PORT,
        help="UDP-порт автопоиска",
    )
    parser.add_argument("-v", "--verbose", action="store_true", help="подробный лог")
    return parser


def main() -> None:
    args = build_parser().parse_args()
    logging.basicConfig(
        level=logging.DEBUG if args.verbose else logging.INFO,
        format="%(message)s",
    )
    try:
        asyncio.run(run(args))
    except KeyboardInterrupt:
        pass


if __name__ == "__main__":
    main()
