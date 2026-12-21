"""Archivo: fake_sqlplus.py. Modulo certificados.
Doble de SQL*Plus ejecutado como proceso Python local, sin red ni Oracle.
Persiste solo estados y eventos sinteticos, nunca entrada SQL o valores de prueba.
"""
import json
from pathlib import Path
import re
import sys

sys.path.insert(0, str(Path(__file__).resolve().parent.parent))
from channel_preflight import BANNER, CLOSED

path = Path(sys.argv[1])
mode = sys.argv[2]
if not path.exists():
    path.write_text(json.dumps({"accounts": CLOSED, "events": [], "snapshots": 0, "connections": 0}))
state = json.loads(path.read_text())
state["connections"] += 1
path.write_text(json.dumps(state))
snapshots = 0


def snapshot():
    global snapshots
    snapshots += 1
    state["snapshots"] += 1
    print("CONTEXT|SYS|SYS|TRUE|OS|NULL|XE|SIGI4C|4|NO_PROXY")
    print("PDB|4|1920191437|61A7589F43EB011FE063020013ACF074|READ WRITE")
    serial = "45457" if mode == "swap" and snapshots >= 4 else "45456"
    print("PROCESS_MAP|282|" + serial + "|4|2176|0|DEDICATED|2182|2182|PROCESS")
    print("CONNECT_INFO|282|" + serial + "|INTERNAL|" + BANNER + "|Home-based|SQL*PLUS")
    for account, pair in sorted(state["accounts"].items()):
        if mode == "bad_locked" and pair == ["LOCKED", "PASSWORD"] and account == "SIGI4C_RO":
            pair = ["OPEN", "PASSWORD"]
        if mode == "bad_open" and pair == ["OPEN", "PASSWORD"]:
            pair = ["LOCKED", "PASSWORD"]
        print("ACCOUNT|" + account + "|" + "|".join(pair))
    print("LAB_SESSIONS|" + ("1" if mode == "sessions" else "0"))
    print("OWN_TRACE|" + ("ENABLED" if mode == "trace" else "DISABLED") + "|FALSE|FALSE")
    print("PARAMETER|event|UNSET")
    print("PARAMETER|sql_trace|FALSE")
    print("AUDIT_POLICY|ORA_SECURECONFIG|BY USER|ALL USERS")
    print("AUDIT_ACTION|ALTER USER|NONE|YES")


pending = []
for line in sys.stdin:
    if line.startswith("EXIT "):
        state["events"].append("CLIENT_EXIT")
        path.write_text(json.dumps(state))
        sys.exit(0)
    marker = re.fullmatch(r"SELECT '(FRAME\|[0-9]+)' FROM DUAL;\s*", line)
    if not marker:
        pending.append(line)
        continue
    text = "".join(pending)
    pending.clear()
    if "SELECT 'CONTEXT|" in text:
        snapshot()
    if re.search(r"^ALTER USER ", text, re.M):
        ddl = re.search(r'ALTER USER "(SIGI4C_RO|SIGI4C_REG)" (.+) CONTAINER=CURRENT;', text)
        if ddl is None:
            sys.exit(4)
        account, clause = ddl.groups()
        if mode == "restore_error" and clause == "NO AUTHENTICATION ACCOUNT LOCK":
            print("ORA-01031: private diagnostic omitted", flush=True)
            sys.exit(1)
        if clause.startswith("IDENTIFIED BY"):
            state["accounts"][account] = ["LOCKED", "PASSWORD"]
            state["events"].append(account + ":CONVERT")
        elif clause == "ACCOUNT UNLOCK":
            if state["accounts"][account] != ["LOCKED", "PASSWORD"]:
                sys.exit(5)
            state["accounts"][account] = ["OPEN", "PASSWORD"]
            state["events"].append(account + ":UNLOCK")
        elif clause == "NO AUTHENTICATION ACCOUNT LOCK":
            state["accounts"][account] = ["LOCKED", "NONE"]
            state["events"].append(account + ":RESTORE")
        else:
            sys.exit(6)
        path.write_text(json.dumps(state))
        if mode == "sql_error" and clause.startswith("IDENTIFIED BY"):
            print("ORA-00988: private diagnostic omitted", flush=True)
            sys.exit(1)
        if mode == "connection_lost" and clause.startswith("IDENTIFIED BY"):
            print("ORA-03113: private diagnostic omitted", flush=True)
            sys.exit(1)
        if mode == "eof" and clause.startswith("IDENTIFIED BY"):
            sys.exit(1)
        if mode == "timeout" and clause.startswith("IDENTIFIED BY"):
            # Simula llamada sin acuse hasta que el supervisor cierre su cliente.
            sys.stdin.readline()
            sys.exit(1)
        if mode == "echo" and clause.startswith("IDENTIFIED BY"):
            # Se prueba que el transporte descarte incluso un eco privado inesperado.
            print(text, flush=True)
        if mode == "wrong_ack" and clause.startswith("IDENTIFIED BY"):
            print("UNEXPECTED_ACK", flush=True)
        print("DDL_GUARD")
    path.write_text(json.dumps(state))
    print(marker[1], flush=True)
