"""Typed command contract for offline simulation. No PS5 transport or memory I/O."""
import re
import threading
import uuid

WEATHER = ('Sunny', 'Clear', 'Clouds', 'Overcast', 'Dark overcast', 'Misty', 'Fog', 'Drizzle', 'Shower', 'Rain', 'Thunder', 'Thunderstorm', 'Hurricane', 'Sandstorm')
SPECS = {
    'player.god': ('toggle',), 'player.never_wanted': ('toggle',),
    'vehicle.god': ('toggle',), 'world.freeze_time': ('toggle',),
    'world.hold_weather': ('toggle',), 'vehicle.repair': ('action',),
    'world.teleport_waypoint': ('action',), 'teleport.forward': ('action',),
    'player.jump_height': ('integer', 1, 10, 1),
    'teleport.forward_distance': ('integer', 5, 500, 5),
    'world.hour': ('integer', 0, 23, 1), 'world.minute': ('integer', 0, 59, 1),
    'world.weather': ('choice', WEATHER),
}

class CommandError(ValueError):
    pass

class SimulatorAdapter:
    def __init__(self):
        self.lock = threading.Lock()
        self.session = uuid.uuid4().hex
        self.revision = 0
        self.state = {k: False for k, spec in SPECS.items() if spec[0] == 'toggle'}
        self.seen = {}

    def status(self):
        with self.lock:
            return {'mode': 'simulator', 'ps5_connected': False, 'adapter_ready': False,
                    'session': self.session, 'revision': self.revision, 'state': dict(self.state),
                    'capabilities': {k: {'kind': spec[0], 'simulated': True, 'live_enabled': False} for k, spec in SPECS.items()}}

    def execute(self, request):
        if type(request) is not dict or not {'id', 'session', 'request_id'} <= request.keys():
            raise CommandError('Invalid request')
        key, rid = request['id'], request['request_id']
        if type(key) is not str or key not in SPECS:
            raise CommandError('Unsupported command')
        if type(rid) is not str or not re.fullmatch(r'[A-Za-z0-9_-]{1,64}', rid):
            raise CommandError('Invalid request ID')
        spec = SPECS[key]; kind = spec[0]
        expected = {'id', 'session', 'request_id'} | ({'value'} if kind != 'action' else set())
        if request.keys() != expected: raise CommandError('Unexpected or missing fields')
        value = request.get('value')
        if kind == 'toggle' and type(value) is not bool: raise CommandError('Expected boolean')
        if kind == 'integer':
            lo, hi, step = spec[1:]
            if type(value) is not int or not lo <= value <= hi or (value-lo) % step:
                raise CommandError('Invalid integer selection')
        if kind == 'choice' and (type(value) is not str or value not in spec[1]):
            raise CommandError('Invalid preset')
        with self.lock:
            if request['session'] != self.session: raise CommandError('Stale session')
            signature = (key, value)
            if rid in self.seen:
                old, result = self.seen[rid]
                if old != signature: raise CommandError('Conflicting request ID')
                return dict(result, duplicate=True)
            if len(self.seen) >= 1024: raise CommandError('Session capacity reached; start a new simulator')
            if kind != 'action': self.state[key] = value
            self.revision += 1
            result = {'id': key, 'request_id': rid, 'session': self.session, 'revision': self.revision,
                      'outcome': 'simulated', 'applied_to_console': False, 'duplicate': False}
            self.seen[rid] = (signature, result)
            return dict(result)
