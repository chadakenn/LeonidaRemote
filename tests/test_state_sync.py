import unittest
from tools.state_sync import StateSync

def sample(requested=0, tracked=0, override=0):
    return dict(mode='read-only', god_requested_raw=requested,
                god_tracked_raw=tracked, ped_override_raw=override)

class SyncTests(unittest.TestCase):
    def setUp(self):
        self.sync = StateSync()
        self.g = self.sync.connect()
    def put(self, seq, data, now=10):
        return self.sync.ingest(self.g, seq, data, now)
    def test_initial(self):
        self.assertEqual(self.sync.view(10)['status'], 'awaiting_sample')
    def test_controller_changes(self):
        for seq, value in enumerate((0,1,0)):
            self.put(seq, sample(value,value))
            self.assertEqual(self.sync.view(10)['status'], 'observed_on' if value else 'observed_off')
    def test_transition(self):
        self.put(1,sample(1,0))
        self.assertEqual(self.sync.view(10)['status'],'transition')
    def test_override(self):
        self.put(1,sample(0,0,1))
        self.assertEqual(self.sync.view(10)['status'],'override_observed')
    def test_stale(self):
        self.put(1,sample(1,1))
        r=self.sync.view(13)
        self.assertEqual(r['status'],'stale'); self.assertIsNone(r['tracked'])
    def test_disconnect(self):
        self.put(1,sample(1,1)); self.sync.disconnect(self.g)
        self.assertEqual(self.sync.view(10)['status'],'disconnected')
        self.assertFalse(self.put(2,sample()))
    def test_reconnect(self):
        self.put(1,sample(1,1)); self.sync.connect()
        self.assertFalse(self.put(2,sample(1,1)))
        self.assertFalse(self.sync.disconnect(self.g))
        self.assertEqual(self.sync.view(10)['status'],'awaiting_sample')
    def test_out_of_order(self):
        self.put(2,sample(1,1)); self.assertFalse(self.put(1,sample()))
        self.assertEqual(self.sync.view(10)['status'],'observed_on')
    def test_invalid_sample_clears(self):
        self.put(1,sample(1,1)); self.put(2,sample(9,0))
        self.assertEqual(self.sync.view(10)['status'],'invalid_sample')
    def test_simulator_not_observation(self):
        s=sample(); s['mode']='simulator'; self.put(1,s)
        self.assertEqual(self.sync.view(10)['status'],'invalid_sample')
    def test_no_verified_game_effect(self):
        self.put(1,sample(1,1)); r=self.sync.view(10)
        self.assertIsNone(r['observed_game_effect']); self.assertFalse(r['live_enabled']); self.assertFalse(r['adapter_ready'])
    def test_clock_regression(self):
        self.put(1,sample(),10); self.assertFalse(self.put(2,sample(1,1),9))
        self.assertEqual(self.sync.view(9)['status'],'stale')
    def test_invalid_ttl(self):
        for ttl in (0,-1,float('nan'),float('inf')):
            with self.assertRaises(ValueError): StateSync(ttl)

if __name__=='__main__': unittest.main()
