#!/usr/bin/env python3
import fcntl
import json
import math
import os
import re
import secrets
import stat
import struct
import sys
import time

limit=8192
origin=re.fullmatch(r"chrome-extension://[a-p]{32}/",sys.argv[1] if len(sys.argv)>1 else "")
if not origin:
    sys.exit(1)

directory=os.path.expanduser("~/Library/Caches/ApertureBrowserMedia")
try:
    os.mkdir(directory,0o700)
except FileExistsError:
    pass

dirfd=os.open(directory,os.O_RDONLY|os.O_DIRECTORY|os.O_NOFOLLOW)
info=os.fstat(dirfd)
if info.st_uid!=os.getuid() or stat.S_IMODE(info.st_mode)!=0o700 or os.path.realpath(directory)!=directory:
    sys.exit(1)

session=secrets.token_hex(16)
lock=os.open("lock",os.O_RDWR|os.O_CREAT|os.O_NOFOLLOW,0o600,dir_fd=dirfd)
info=os.fstat(lock)
if info.st_uid!=os.getuid() or not stat.S_ISREG(info.st_mode) or stat.S_IMODE(info.st_mode)!=0o600:
    sys.exit(1)

def exclusive(func):
    fcntl.flock(lock,fcntl.LOCK_EX)
    try:
        func()
    finally:
        fcntl.flock(lock,fcntl.LOCK_UN)

def clear():
    def remove():
        try:
            fd=os.open("state.json",os.O_RDONLY|os.O_NONBLOCK|os.O_NOFOLLOW,dir_fd=dirfd)
            try:
                info=os.fstat(fd)
                if info.st_uid!=os.getuid() or not stat.S_ISREG(info.st_mode) or stat.S_IMODE(info.st_mode)!=0o600:
                    return
                raw=os.read(fd,limit+1)
            finally:
                os.close(fd)
            if len(raw)<=limit and json.loads(raw).get("session")==session:
                os.unlink("state.json",dir_fd=dirfd)
        except (OSError,ValueError,AttributeError):
            pass
    exclusive(remove)

def number(value):
    return value if type(value) in (float,int) and math.isfinite(value) and 0<=value<=604800 else None

def media(value):
    if not isinstance(value,dict):
        return None
    if not all(isinstance(value.get(k),str) and len(value[k])<=256 for k in ("title","artist","album")):
        return None
    title=value["title"].strip()
    duration=number(value.get("duration"))
    position=number(value.get("position"))
    playing=value.get("playing")
    if not title or duration is None or position is None or type(playing) is not bool:
        return None
    art=value.get("art","")
    if not isinstance(art,str) or not re.fullmatch(r"https://(?:i[.]scdn[.]co/image/[a-fA-F0-9]{20,128}|i1[.]sndcdn[.]com/[A-Za-z0-9._-]{1,240}[.](?:jpg|jpeg|png))",art,re.IGNORECASE):
        art=""
    return {"title":title,"artist":value["artist"],"album":value["album"],"duration":duration,"position":position,"playing":playing,"art":art}

def publish(value):
    raw=json.dumps({"session":session,"time":int(time.time()*1000),**value},ensure_ascii=True,separators=(",",":")).encode()
    if len(raw)>limit:
        clear()
        return
    name="state."+secrets.token_hex(16)
    def write():
        try:
            fd=os.open(name,os.O_WRONLY|os.O_CREAT|os.O_EXCL|os.O_NOFOLLOW,0o600,dir_fd=dirfd)
            with os.fdopen(fd,"wb") as file:
                file.write(raw)
            os.replace(name,"state.json",src_dir_fd=dirfd,dst_dir_fd=dirfd)
        finally:
            try: os.unlink(name,dir_fd=dirfd)
            except FileNotFoundError: pass
    exclusive(write)

def main():
    source=sys.stdin.buffer
    while True:
        head=source.read(4)
        if len(head)!=4: break
        size=struct.unpack("=I",head)[0]
        if not 0<size<=limit: break
        raw=source.read(size)
        if len(raw)!=size: break
        msg=json.loads(raw)
        value=media(msg.get("media")) if isinstance(msg,dict) else None
        if value is None: clear()
        else: publish(value)

try:
    main()
except (OSError,ValueError,UnicodeError,OverflowError):
    pass
finally:
    clear()
    os.close(lock)
    os.close(dirfd)
