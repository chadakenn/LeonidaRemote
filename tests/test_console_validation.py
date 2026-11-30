import unittest
from tools.console_validation import evaluate, PHASES


def fixtures():
    return {name: [dict(readiness=dict(identity=(42,'PPSA38500','01.002.001'),
                 frame=100+i*30, script_frame=99+i*30, script_calls=80+i*30, guard=0, hook_ok=1),
                 state=dict(mode='read-only', god_requested_raw=value, god_tracked_raw=value,
                            ped_override_raw=0)) for i in range(3)] for name,value in PHASES}


class ConsoleValidationTests(unittest.TestCase):
    def test_roundtrip(self):
        r = evaluate(fixtures())
        self.assertEqual(r['status'], 'manual_state_roundtrip_observed')
        self.assertEqual(len(r['phases']), 3)
        self.assertFalse(r['live_enabled'] or r['adapter_ready'] or r['game_effect_verified'])
    def test_missing_phase(self):
        p=fixtures(); del p['on']; self.assertEqual(evaluate(p)['status'],'incomplete')
    def test_short_phase(self):
        p=fixtures(); p['on'].pop(); self.assertEqual(evaluate(p)['status'],'incomplete')
    def test_wrong_game(self):
        p=fixtures(); p['on'][0]['readiness']['identity']=(42,'OTHER','01.002.001')
        self.assertEqual(evaluate(p)['status'],'unsupported_game')
    def test_restart(self):
        p=fixtures(); p['off_after'][0]['readiness']['identity']=(43,'PPSA38500','01.002.001')
        self.assertEqual(evaluate(p)['status'],'session_changed')
    def test_guard(self):
        p=fixtures(); p['on'][1]['readiness']['guard']=1; self.assertEqual(evaluate(p)['status'],'guard_active')
    def test_stall(self):
        p=fixtures(); p['on'][1]['readiness']=p['on'][0]['readiness']; self.assertEqual(evaluate(p)['status'],'activity_not_confirmed')
    def test_override(self):
        p=fixtures(); p['on'][0]['state']['ped_override_raw']=1; self.assertEqual(evaluate(p)['status'],'state_unverified_or_override')
    def test_not_applied(self):
        p=fixtures(); p['on'][0]['state']['god_tracked_raw']=0; self.assertEqual(evaluate(p)['status'],'expected_state_not_observed')
    def test_not_restored(self):
        p=fixtures(); p['off_after'][0]['state']['god_requested_raw']=1; self.assertEqual(evaluate(p)['status'],'expected_state_not_observed')
    def test_bad_mode(self):
        p=fixtures(); p['on'][0]['state']['mode']='simulator'; self.assertEqual(evaluate(p)['status'],'state_unverified_or_override')

if __name__ == '__main__': unittest.main()
