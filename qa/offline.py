"""Restrict this Linux process and its descendants to offline processing."""

import ctypes as c
import errno
import os
import socket


def restrict():
    os.environ.update(
        HF_HUB_OFFLINE="1", HF_HUB_DISABLE_TELEMETRY="1", DO_NOT_TRACK="1"
    )
    lib = c.CDLL("libseccomp.so.2")
    lib.seccomp_init.restype = c.c_void_p
    ctx = c.c_void_p(lib.seccomp_init(0x7FFF0000))
    if not ctx:
        raise RuntimeError("Cannot initialize offline policy")
    for name in (
        b"socket",
        b"connect",
        b"sendto",
        b"sendmsg",
        b"sendmmsg",
        b"io_uring_setup",
    ):
        nr = lib.seccomp_syscall_resolve_name(name)
        if nr < 0 or lib.seccomp_rule_add(ctx, 0x50000 | errno.EPERM, nr, 0) != 0:
            raise RuntimeError(name)
    if lib.seccomp_load(ctx) != 0:
        raise RuntimeError("Failed to restrict networking")
    lib.seccomp_release(ctx)
    try:
        socket.socket()
    except PermissionError:
        return
    raise RuntimeError("Network restriction missing")
