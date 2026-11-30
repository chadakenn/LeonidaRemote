import unittest
from concurrent.futures import ThreadPoolExecutor
from tools.command_adapter import SimulatorAdapter, CommandError

class AdapterTests(unittest.TestCase):
    def setUp(self): self.a = SimulatorAdapter()
    def req(self, key, **kw):
        return dict(id=key, session=self.a.session, request_id='r1', **kw)
    def test_toggle(self):
        self.a.execute(self.req('player.god', value=True))
        self.assertTrue(self.a.status()['state']['player.god'])
        self.assertFalse(self.a.status()['state']['vehicle.god'])
    def test_boolean_strict(self):
        for v in (1, 'true', None):
            with self.assertRaises(CommandError): self.a.execute(self.req('player.god', value=v))
    def test_integer_bounds(self):
        for v in (0, 11, True, 1.0):
            with self.assertRaises(CommandError): self.a.execute(self.req('player.jump_height', value=v))
    def test_step(self):
        with self.assertRaises(CommandError): self.a.execute(self.req('teleport.forward_distance', value=6))
        self.a.execute(self.req('teleport.forward_distance', value=500))
    def test_preset(self):
        with self.assertRaises(CommandError): self.a.execute(self.req('world.weather', value='fake'))
        self.a.execute(self.req('world.weather', value='Sunny'))
    def test_action_no_value(self):
        with self.assertRaises(CommandError): self.a.execute(self.req('vehicle.repair', value=True))
    def test_duplicate(self):
        q=self.req('vehicle.repair'); self.a.execute(q)
        self.assertTrue(self.a.execute(q)['duplicate']); self.assertEqual(self.a.revision, 1)
    def test_conflicting_id(self):
        self.a.execute(self.req('player.god', value=True))
        with self.assertRaises(CommandError): self.a.execute(self.req('player.god', value=False))
    def test_stale_session(self):
        q=self.req('vehicle.repair'); q['session']='old'
        with self.assertRaises(CommandError): self.a.execute(q)
    def test_unknown_command(self):
        with self.assertRaises(CommandError): self.a.execute(self.req('unknown'))
    def test_no_console_claim(self):
        r=self.a.execute(self.req('vehicle.repair'))
        self.assertFalse(r['applied_to_console']); self.assertFalse(self.a.status()['adapter_ready'])
        self.assertTrue(all(not v['live_enabled'] for v in self.a.status()['capabilities'].values()))
    def test_concurrent_retry(self):
        q=self.req('vehicle.repair')
        with ThreadPoolExecutor(max_workers=8) as p: results=list(p.map(self.a.execute,[q]*20))
        self.assertEqual(sum(not r['duplicate'] for r in results),1)
    def test_extra_fields(self):
        with self.assertRaises(CommandError): self.a.execute(self.req('vehicle.repair', address=123))
    def test_rejected_not_counted(self):
        with self.assertRaises(CommandError): self.a.execute(self.req('world.minute', value=60))
        self.assertEqual(self.a.revision,0)

if __name__=='__main__': unittest.main()
