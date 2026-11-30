"""Observe a manual OFF/ON/OFF test of Leonida God Mode; never write console state."""
import argparse
import ipaddress
import json
import socket
import sys
import time
from .readiness import ReadinessProbe, classify
from .locate_leonida import IMAGE_BASE, TITLE, VERSION

PHASES = (('off_before', 0), ('on', 1), ('off_after', 0))
STATE_FIELDS = ((0xa53e0, 4), (0xa53c0, 1), (0xa7f40, 4))
LAN = tuple(ipaddress.ip_network(s) for s in ('10.0.0.0/8', '172.16.0.0/12', '192.168.0.0/16'))


def evaluate(phases):
    result = dict(status='incomplete', phases={}, live_enabled=False,
                  adapter_ready=False, game_effect_verified=False)
    if list(phases) != [name for name, _ in PHASES]:
        return result
    identity = None
    for name, expected in PHASES:
        rows = phases[name]
        if len(rows) != 3:
            return result
        ready = [row['readiness'] for row in rows]
        for sample in ready:
            ident = tuple(sample['identity'])
            if len(ident) != 3 or ident[1:] != (TITLE, VERSION) or not 0 < ident[0] < 2**31:
                result['status'] = 'unsupported_game'
                return result
            if identity is None:
                identity = ident
            if ident != identity:
                result['status'] = 'session_changed'
                return result
        health = classify(ready)['status']
        if health != 'hook_activity_observed':
            result['status'] = health
            return result
        for row in rows:
            s = row['state']
            if s.get('mode') != 'read-only' or s.get('ped_override_raw') != 0:
                result['status'] = 'state_unverified_or_override'
                return result
            if (s.get('god_requested_raw'), s.get('god_tracked_raw')) != (expected, expected):
                result['status'] = 'expected_state_not_observed'
                return result
        result['phases'][name] = 'matched'
    result['status'] = 'manual_state_roundtrip_observed'
    return result


def collect(host):
    with socket.create_connection((host, 744), timeout=3) as sock:
        probe = ReadinessProbe(sock)
        ready = probe.sample()
        pid, title, _ = ready['identity']
        maps = probe.maps(pid)
        for off, size in STATE_FIELDS:
            addr = IMAGE_BASE + off
            if not any(a <= addr and addr+size <= b and prot & 1 for a,b,prot in maps):
                raise RuntimeError('State field not mapped readable')
        state = probe.snapshot(pid, title, IMAGE_BASE)
        if probe.locate()['status'] != 'menu_identified' or probe.foreground() != ready['identity']:
            raise RuntimeError('Session changed')
        return dict(readiness=ready, state=state)


def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument('host', help='Your own PS5 RFC1918 IPv4 address')
    args = p.parse_args()
    try:
        addr = ipaddress.IPv4Address(args.host)
        if not any(addr in network for network in LAN):
            raise ValueError('Use a private LAN IPv4 address')
        phases = {}
        for name, expected in PHASES:
            _prompt(expected)
            rows = []
            for i in range(3):
                rows.append(collect(str(addr)))
                if i < 2:
                    time.sleep(.5)
            phases[name] = rows
        result = evaluate(phases)
        print(json.dumps(dict(result=result, observations=phases), indent=2))
        return 0 if result['status'] == 'manual_state_roundtrip_observed' else 1
    except (OSError, RuntimeError, ValueError, EOFError, KeyboardInterrupt) as exc:
        print(json.dumps(dict(status='diagnostic_failed', error=str(exc), live_enabled=False, adapter_ready=False)))
        return 1


def _prompt(expected):
    print(f"Set God Mode {'ON' if expected else 'OFF'} using the original menu, close the menu, resume story mode, then press Enter: ", file=sys.stderr, flush=True)
    if not sys.stdin.readline():
        raise EOFError('No manual confirmation')


if __name__ == '__main__':
    raise SystemExit(main())
