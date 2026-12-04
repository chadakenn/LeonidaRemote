import contextlib
import io
from pathlib import Path
import tempfile
import unittest
from tools import compare_commands as commands


class CommandComparisonTests(unittest.TestCase):
    def test_instruction_boundaries_and_immediates_are_not_discarded(self):
        self.assertEqual([0,3],commands.instruction_matches([b'a',b'b',b'c',b'a',b'b'],[b'a',b'b']))
        self.assertEqual([],commands.instruction_matches([b'ab',b'c'],[b'a',b'bc']))
        self.assertEqual([],commands.instruction_matches([b'mov-1'],[b'mov-2']))
        self.assertEqual([],commands.instruction_matches([b'a'],[]))

    def test_unknown_original_is_refused_without_guessing_embedded_offset(self):
        with tempfile.TemporaryDirectory() as folder:
            original=Path(folder)/'synthetic.elf'
            original.write_bytes(b'\x7fELF'+bytes(64))
            with self.assertRaisesRegex(ValueError,'fingerprint'):
                commands._loader(original)

    def test_cli_refuses_overwriting_original_even_when_dependencies_are_absent(self):
        with tempfile.TemporaryDirectory() as folder:
            original=Path(folder)/'input.json'
            original.write_bytes(b'keep')
            with contextlib.redirect_stderr(io.StringIO()):
                status=commands.main([str(original),str(original),'--output',str(original)])
            self.assertEqual(2,status)
            self.assertEqual(b'keep',original.read_bytes())
