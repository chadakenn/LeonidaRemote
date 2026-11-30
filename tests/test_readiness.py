import unittest
from tools.readiness import classify, MASK

def samples():
    return [dict(identity=(42,'PPSA38500','01.002.001'),frame=100+i*30,script_frame=99+i*30,script_calls=80+i*30,guard=0,hook_ok=1) for i in range(3)]

class ReadinessTests(unittest.TestCase):
    def test_healthy(self):
        r=classify(samples());self.assertEqual(r['status'],'hook_activity_observed');self.assertFalse(r['adapter_ready']);self.assertFalse(r['live_enabled'])
    def test_short(self): self.assertEqual(classify(samples()[:2])['status'],'insufficient_samples')
    def test_guard(self):
        s=samples();s[1]['guard']=1;self.assertEqual(classify(s)['status'],'guard_active')
    def test_hook(self):
        s=samples();s[1]['hook_ok']=0;self.assertEqual(classify(s)['status'],'hook_not_healthy')
    def test_lag(self):
        s=samples();s[1]['script_frame']=s[1]['frame']-60;self.assertEqual(classify(s)['status'],'script_lag_or_inconsistent_sample')
    def test_stale(self):
        s=samples();s[1]=dict(s[0]);self.assertEqual(classify(s)['status'],'activity_not_confirmed')
    def test_script_stalled(self):
        s=samples();s[1]['script_calls']=s[0]['script_calls'];self.assertEqual(classify(s)['status'],'activity_not_confirmed')
    def test_restart(self):
        s=samples();s[1]['identity']=(43,*s[1]['identity'][1:]);self.assertEqual(classify(s)['status'],'session_changed')
    def test_wrap(self):
        s=samples()
        for i,x in enumerate(s):
            for k in ('frame','script_frame','script_calls'):x[k]=(MASK-10+i*30)&MASK
        self.assertEqual(classify(s)['status'],'hook_activity_observed')
    def test_backward(self):
        s=samples();s[1]['script_calls']=s[0]['script_calls']-1;self.assertEqual(classify(s)['status'],'activity_not_confirmed')

if __name__=='__main__':unittest.main()
