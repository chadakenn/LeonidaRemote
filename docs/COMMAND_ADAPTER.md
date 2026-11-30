# Typed command adapter (offline)
 
The new SimulatorAdapter is a standalone in-process contract prototype. Existing bridge.py HTTP endpoints and the Android branch are unchanged. It neither connects to a PS5 nor modifies game state.

The 13 supported simulated controls comprise five toggles, three actions, four integer settings and one weather choice. The bounds and weather labels were checked against the original ELF using extract_dispatch.py. In particular, Teleport forward is an action; Forward distance is a separate slider. Player and vehicle God mode are separate switches. The weather choice represents an app-level abstraction over separate preset actions, not a verified console argument.

Get status first to obtain the session and capabilities. execute requires id, session and request_id; toggles, integer and choice commands additionally require value. Actions reject value. Each accepted unique request increases revision. Replaying an identical request ID returns the previous simulated outcome with duplicate=true; conflicting reuse and stale sessions fail. After 1024 unique requests a new simulator session is required; no automatic eviction/re-execution. This is in-process deduplication, not durable exactly-once execution on a console. Integer settings and presets have no assumed initial values. Every result explicitly states applied_to_console=false.

Run python3 -m unittest discover -s tests -v (34 local tests passed), and make -C native test (6 passed). GitHub CI and Android integration not verified. No actual dispatcher calls or console transport in this module. A future supported backend must independently validate live state and completion. Do not enable live commands solely from these tests.
