"""Read-only UI state reducer for diagnostic snapshots; no console I/O."""
import math
from dataclasses import dataclass

@dataclass
class StateSync:
    ttl: float = 3.0
    def __post_init__(self):
        if not math.isfinite(self.ttl) or self.ttl <= 0:
            raise ValueError('Invalid freshness interval')
        self.generation = 0
        self.connected = False
        self.sequence = -1
        self.sample = None
        self.received_at = None

    def connect(self):
        self.generation += 1
        self.connected = True
        self.sequence = -1
        self.sample = None
        self.received_at = None
        return self.generation

    def disconnect(self, generation):
        if generation != self.generation:
            return False
        self.connected = False
        self.sample = None
        self.received_at = None
        return True

    def ingest(self, generation, sequence, snapshot, now):
        if not self.connected or generation != self.generation:
            return False
        if type(sequence) is not int or sequence <= self.sequence:
            return False
        if not math.isfinite(now) or (self.received_at is not None and now < self.received_at):
            return False
        self.sequence = sequence
        self.received_at = now
        keys = ('god_requested_raw', 'god_tracked_raw', 'ped_override_raw')
        if (type(snapshot) is not dict or snapshot.get('mode') != 'read-only' or
                any(type(snapshot.get(k)) is not int or snapshot[k] not in (0, 1) for k in keys)):
            self.sample = None
        else:
            self.sample = tuple(snapshot[k] for k in keys)
        return True

    def view(self, now):
        result = dict(status='unknown', requested=None, tracked=None,
                      observed_game_effect=None, live_enabled=False, adapter_ready=False)
        if not self.connected:
            result['status'] = 'disconnected'
        elif self.received_at is None:
            result['status'] = 'awaiting_sample'
        elif not math.isfinite(now) or not 0 <= now-self.received_at < self.ttl:
            result['status'] = 'stale'
        elif self.sample is None:
            result['status'] = 'invalid_sample'
        else:
            requested, tracked, override = self.sample
            result.update(requested=bool(requested), tracked=bool(tracked))
            result['status'] = ('override_observed' if override else
                                'transition' if requested != tracked else
                                'observed_on' if tracked else 'observed_off')
        return result
