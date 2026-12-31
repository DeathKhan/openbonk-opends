# SPDX-License-Identifier: GPL-3.0-or-later
"""Optional SDL gamepad navigation. Do not consume input when the window is inactive."""

import ctypes as c


class Pads:
    def __init__(self):
        self.handles = {}
        try:
            self.lib = c.CDLL("libSDL2.so")
            self.lib.SDL_GameControllerOpen.restype = c.c_void_p
            self.lib.SDL_GameControllerClose.argtypes = [c.c_void_p]
            self.lib.SDL_GameControllerGetJoystick.argtypes = [c.c_void_p]
            self.lib.SDL_GameControllerGetJoystick.restype = c.c_void_p
            self.lib.SDL_JoystickInstanceID.argtypes = [c.c_void_p]
            self.lib.SDL_SetHint(b"SDL_JOYSTICK_ALLOW_BACKGROUND_EVENTS", b"1")
            if self.lib.SDL_InitSubSystem(0x2000) != 0:
                self.lib = None
        except OSError:
            self.lib = None

    def poll(self):
        if not self.lib:
            return
        buf = c.create_string_buffer(64)
        while self.lib.SDL_PollEvent(buf):
            kind = c.c_uint.from_buffer(buf).value
            which = c.c_int.from_buffer(buf, 8).value
            if kind == 0x653:
                handle = self.lib.SDL_GameControllerOpen(which)
                if handle:
                    ident = self.lib.SDL_JoystickInstanceID(self.lib.SDL_GameControllerGetJoystick(handle))
                    self.handles[ident] = handle
            elif kind == 0x654 and which in self.handles:
                self.lib.SDL_GameControllerClose(self.handles.pop(which))
            elif kind == 0x651:
                key = {
                    0: "BUTTON_A",
                    1: "BUTTON_B",
                    2: "BUTTON_X",
                    3: "BUTTON_Y",
                    6: "BUTTON_START",
                    9: "BUTTON_L1",
                    10: "BUTTON_R1",
                    11: "DPAD_UP",
                    12: "DPAD_DOWN",
                    13: "DPAD_LEFT",
                    14: "DPAD_RIGHT",
                }.get(buf.raw[12])
                if key:
                    yield key
