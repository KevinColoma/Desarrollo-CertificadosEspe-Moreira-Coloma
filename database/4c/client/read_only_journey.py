"""Archivo: read_only_journey.py. Modulo certificados.
Secuencia B/C/D condicionada por resultados y restitucion entre fases.
Recibe autorizaciones reales y consumidores de lectura; no las crea ni habilita E.
"""
from dataclasses import dataclass, field
from contextlib import contextmanager
from datetime import datetime, timezone
import signal
import threading
from oracle_admin import AdminClient
from channel_preflight import ClientError, require


@dataclass
class JourneyResult:
    completed: list = field(default_factory=list)
    stopped_at: str | None = None
    error: str | None = None
    closures: dict = field(default_factory=dict)
    data: dict = field(default_factory=dict, repr=False)


@contextmanager
def restoration_signals(active_until):
    """SIGTERM/caducidad interrumpen consumo y dejan ejecutar finally de restitucion."""
    require(threading.current_thread() is threading.main_thread(), "PROTOCOL")
    require(signal.getitimer(signal.ITIMER_REAL) == (0.0, 0.0), "PROTOCOL")
    previous = {s: signal.getsignal(s) for s in (signal.SIGTERM, signal.SIGALRM)}
    def interrupt(signum, frame):
        raise KeyboardInterrupt()
    try:
        for signum in previous:
            signal.signal(signum, interrupt)
        remaining = (active_until - datetime.now(timezone.utc)).total_seconds()
        require(remaining > 0, "EXPIRED")
        signal.setitimer(signal.ITIMER_REAL, remaining)
        yield
    finally:
        signal.setitimer(signal.ITIMER_REAL, 0)
        for signum, handler in previous.items():
            signal.signal(signum, handler)


def run(approvals, consumers, client_factory=AdminClient):
    require(bool(approvals), "SCOPE")
    for value in approvals.values():
        value.check()
    with restoration_signals(min(value.active_until for value in approvals.values())):
        return _run(approvals, consumers, client_factory)


def _run(approvals, consumers, client_factory):
    """Consumidores reciben secretos solo en memoria y deben cerrar recursos antes de volver."""
    phases = tuple(p for p in ("B", "C", "D") if p in approvals)
    require(phases in (("B",), ("B", "C"), ("B", "C", "D"))
            and set(phases) == set(approvals) == set(consumers), "SCOPE")
    # Toda autorizacion debe estar vigente antes incluso del primer acceso administrativo.
    for phase in phases:
        require(approvals[phase].phase == phase, "SCOPE")
        approvals[phase].check()
    result = JourneyResult()
    for phase in phases:
        client = client_factory(approvals[phase])
        failure = None
        try:
            with client:
                for account in sorted(approvals[phase].accounts):
                    client.provision(account)
                result.data[phase] = client.consume_once(
                    lambda credentials: consumers[phase](credentials, dict(result.data)))
        except ClientError as error:
            failure = error.code
        except Exception:
            failure = "PRIVATE_FAILURE"
        outcome = client.finish()
        result.closures[phase] = outcome
        if failure is not None or outcome.error is not None or not (
                outcome.restored and outcome.zero_sessions and outcome.client_closed):
            result.stopped_at = phase
            result.error = outcome.error or failure or "RECOVERY"
            break
        result.completed.append(phase)
    return result


if __name__ == "__main__":
    print("B/C/D no ejecutadas: faltan autorizacion operativa nueva y consumidores aprobados.")
